package com.example.pushupalarm

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/** In-memory only on purpose: if the process dies, the alarm lock is gone too (anti-brick). */
object AlarmState {
    @Volatile var active = false
    @Volatile var visible = false
    @Volatile var target = 10
    @Volatile var activity: WeakReference<Activity>? = null
}

fun launchAlarmUi(c: Context) {
    try {
        c.startActivity(
            Intent(c, AlarmActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
        )
    } catch (_: Exception) { }
}

class AlarmService : Service() {
    companion object {
        const val ACTION_STOP = "com.example.pushupalarm.STOP"
        const val MAX_MS = 5 * 60 * 1000L           // hard cap: 5 minutes
        private const val CHANNEL = "alarm"
        fun startIntent(c: Context, id: Int) = Intent(c, AlarmService::class.java).putExtra("id", id)
        fun stop(c: Context) { c.startService(Intent(c, AlarmService::class.java).setAction(ACTION_STOP)) }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private var originalVol = -1
    private var volumePct = 100
    private var lastLaunch = 0L

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finishAlarm(kill = false); return START_NOT_STICKY }

        val alarm = Store.get(this, intent?.getIntExtra("id", -1) ?: -1)
        startInForeground(alarm?.pushUps ?: 0)   // must always be called after startForegroundService
        if (alarm == null) { stopSelf(); return START_NOT_STICKY }
        if (AlarmState.active) return START_NOT_STICKY // another alarm already ringing

        AlarmState.active = true
        AlarmState.target = alarm.pushUps
        volumePct = alarm.volume

        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pushupalarm:ring").apply { acquire(MAX_MS + 30_000) }
        originalVol = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        startSound()
        handler.post(enforcer)
        handler.postDelayed({ finishAlarm(kill = true) }, MAX_MS)   // 5-minute failsafe
        launchAlarmUi(AlarmLockService.instance ?: this)
        return START_NOT_STICKY
    }

    /** Every 100 ms: force volume, keep screen on, make sure the alarm UI is in front. */
    private val enforcer = object : Runnable {
        override fun run() {
            enforceVolume()
            wakeScreen()
            val now = SystemClock.uptimeMillis()
            if (AlarmState.active && !AlarmState.visible && now - lastLaunch > 150) {
                lastLaunch = now
                launchAlarmUi(AlarmLockService.instance ?: this@AlarmService)
            }
            handler.postDelayed(this, 100)
        }
    }

    private fun enforceVolume() {
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val want = (max * volumePct / 100f).roundToInt().coerceIn(1, max)
            if (audio.isStreamMute(AudioManager.STREAM_ALARM))
                audio.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_UNMUTE, 0)
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) != want)
                audio.setStreamVolume(AudioManager.STREAM_ALARM, want, 0)
        } catch (_: SecurityException) { }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen() {
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isInteractive) {
            pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "pushupalarm:screen")
                .acquire(3000)
        }
    }

    private fun startSound() {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setVolume(1f, 1f)
                prepare()
                start()
            }
        } catch (_: Exception) { }
    }

    private fun startInForeground(pushUps: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Wake up!")
            .setContentText("Do $pushUps push-ups to stop the alarm")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        AlarmState.active = false
        runCatching { player?.stop() }
        player?.release(); player = null
        if (originalVol >= 0) runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, originalVol, 0) }
        originalVol = -1
        wake?.let { if (it.isHeld) it.release() }; wake = null
    }

    private fun finishAlarm(kill: Boolean) {
        cleanup()
        AlarmState.activity?.get()?.finishAndRemoveTask()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (kill) Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) }, 700)
    }

    override fun onDestroy() { cleanup(); super.onDestroy() }
}

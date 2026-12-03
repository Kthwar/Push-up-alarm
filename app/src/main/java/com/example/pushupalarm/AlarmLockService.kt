package com.example.pushupalarm

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Does nothing unless an alarm is ringing. While it is, any window from another package
 * (Home, recents, notification shade, Settings, lock screen...) pulls the alarm UI back to the front.
 */
class AlarmLockService : AccessibilityService() {
    companion object {
        @Volatile var instance: AlarmLockService? = null
    }

    private var last = 0L

    override fun onServiceConnected() { instance = this }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (!AlarmState.active || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        val now = SystemClock.uptimeMillis()
        if (now - last < 300) return
        last = now
        launchAlarmUi(this)
    }

    override fun onKeyEvent(e: KeyEvent): Boolean = AlarmState.active && when (e.keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> true
        else -> false
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
}

fun isLockServiceEnabled(c: Context): Boolean {
    val enabled = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val cn = ComponentName(c, AlarmLockService::class.java)
    return enabled.split(':').any { it == cn.flattenToString() || it == cn.flattenToShortString() }
}

package com.example.pushupalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,        // bitmask, Mon = bit 0 ... Sun = bit 6; 0 = does not repeat
    val date: Long = -1,      // epoch day for a one-off alarm scheduled in advance; -1 = next occurrence
    val pushUps: Int = 10,
    val volume: Int = 100,    // percent of max ALARM-stream volume
    val enabled: Boolean = true,
) {
    /** Epoch millis of the next ring, or null if there is none (e.g. one-off date in the past). */
    fun nextTrigger(now: ZonedDateTime = ZonedDateTime.now()): Long? {
        val time = LocalTime.of(hour, minute)
        fun at(d: LocalDate) = ZonedDateTime.of(d, time, now.zone)
        val today = now.toLocalDate()
        val result: ZonedDateTime? = when {
            days != 0 -> (0L..7L).map { at(today.plusDays(it)) }
                .firstOrNull { it.isAfter(now) && ((days and (1 shl (it.dayOfWeek.value - 1))) != 0) }
            date >= 0 -> at(LocalDate.ofEpochDay(date)).takeIf { it.isAfter(now) }
            else -> at(today).let { if (it.isAfter(now)) it else at(today.plusDays(1)) }
        }
        return result?.toInstant()?.toEpochMilli()
    }
}

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    fun all(c: Context): List<Alarm> = runCatching {
        val str = prefs(c).getString("list", "[]") ?: "[]"
        val arr = JSONArray(str)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Alarm(
                id = o.optInt("id", i + 1),
                hour = o.optInt("h", 7),
                minute = o.optInt("m", 0),
                days = o.optInt("days", 0),
                date = o.optLong("date", -1L),
                pushUps = o.optInt("n", 10),
                volume = o.optInt("vol", 100),
                enabled = o.optBoolean("on", true)
            )
        }
    }.getOrDefault(emptyList())

    private fun write(c: Context, list: List<Alarm>) = runCatching {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("h", it.hour).put("m", it.minute).put("days", it.days)
                .put("date", it.date).put("n", it.pushUps).put("vol", it.volume).put("on", it.enabled))
        }
        prefs(c).edit().putString("list", arr.toString()).apply()
    }

    fun get(c: Context, id: Int) = all(c).firstOrNull { it.id == id }
    fun upsert(c: Context, a: Alarm) = write(c, all(c).filter { it.id != a.id } + a)
    fun delete(c: Context, id: Int) = write(c, all(c).filter { it.id != id })
}

object Scheduler {
    private fun pi(c: Context, id: Int) = PendingIntent.getBroadcast(
        c, id, Intent(c, AlarmReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun cancel(c: Context, id: Int) = runCatching {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, id))
    }

    fun schedule(c: Context, a: Alarm) {
        cancel(c, a.id)
        if (!a.enabled) return
        val t = a.nextTrigger() ?: return
        val show = PendingIntent.getActivity(c, a.id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = c.getSystemService(AlarmManager::class.java)
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), pi(c, a.id))
        } catch (e: SecurityException) {
            e.printStackTrace()
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(intent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun rescheduleAll(c: Context) = Store.all(c).forEach { schedule(c, it) }
}

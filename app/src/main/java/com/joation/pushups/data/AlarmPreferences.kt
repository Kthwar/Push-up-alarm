package com.joation.pushups.data

import android.content.Context
import android.content.SharedPreferences

class AlarmPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("pushup_alarm_prefs", Context.MODE_PRIVATE)

    var hour: Int
        get() = prefs.getInt(KEY_HOUR, 7)
        set(value) = prefs.edit().putInt(KEY_HOUR, value).apply()

    var minute: Int
        get() = prefs.getInt(KEY_MINUTE, 0)
        set(value) = prefs.edit().putInt(KEY_MINUTE, value).apply()

    var pushupGoal: Int
        get() = prefs.getInt(KEY_PUSHUP_GOAL, 10)
        set(value) = prefs.edit().putInt(KEY_PUSHUP_GOAL, value).apply()

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_IS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_ENABLED, value).apply()

    fun getAlarm(): AlarmItem {
        return AlarmItem(
            hour = hour,
            minute = minute,
            pushupGoal = pushupGoal,
            isEnabled = isEnabled
        )
    }

    fun saveAlarm(alarm: AlarmItem) {
        hour = alarm.hour
        minute = alarm.minute
        pushupGoal = alarm.pushupGoal
        isEnabled = alarm.isEnabled
    }

    companion object {
        private const val KEY_HOUR = "key_hour"
        private const val KEY_MINUTE = "key_minute"
        private const val KEY_PUSHUP_GOAL = "key_pushup_goal"
        private const val KEY_IS_ENABLED = "key_is_enabled"
    }
}

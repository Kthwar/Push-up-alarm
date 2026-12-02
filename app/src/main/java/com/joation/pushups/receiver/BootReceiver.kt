package com.joation.pushups.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.joation.pushups.data.AlarmPreferences
import com.joation.pushups.data.AlarmScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val prefs = AlarmPreferences(context)
            val alarm = prefs.getAlarm()
            if (alarm.isEnabled) {
                val scheduler = AlarmScheduler(context)
                scheduler.schedule(alarm)
            }
        }
    }
}

package com.example.pushupalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", -1)
        val a = Store.get(c, id) ?: return
        if (a.days == 0) Store.upsert(c, a.copy(enabled = false)) // one-off: switch off
        else Scheduler.schedule(c, a)                              // repeating: arm next occurrence
        ContextCompat.startForegroundService(c, AlarmService.startIntent(c, id))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Scheduler.rescheduleAll(c)
}

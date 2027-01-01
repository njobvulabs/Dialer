package com.example.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CalendarReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CalendarReminders.ACTION_REMIND -> {
                val id = intent.getLongExtra(CalendarReminders.KEY_EVENT_ID, -1L)
                if (id <= 0L) return
                val title = intent.getStringExtra(CalendarReminders.KEY_TITLE).orEmpty()
                val startAt = intent.getLongExtra(CalendarReminders.KEY_START_AT, 0L)
                CalendarReminders.show(context, id, title, startAt)
            }
            CalendarReminders.ACTION_DISMISS -> {
                val id = intent.getLongExtra(CalendarReminders.KEY_EVENT_ID, -1L)
                if (id <= 0L) return
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.cancel((30_000L + (id % 20_000L)).toInt())
            }
        }
    }
}

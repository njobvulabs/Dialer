package com.example.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.CalendarEventEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CalendarReminders {
    const val CHANNEL_ID = "calendar_events"
    const val ACTION_REMIND = "com.example.CALENDAR_EVENT_REMIND"
    const val ACTION_DISMISS = "com.example.CALENDAR_EVENT_DISMISS"
    const val KEY_EVENT_ID = "event_id"
    const val KEY_TITLE = "title"
    const val KEY_START_AT = "start_at"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm.getNotificationChannel(CHANNEL_ID) == null
        ) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Calendar reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Event reminders" }
            )
        }
    }

    fun schedule(context: Context, event: CalendarEventEntity) {
        cancel(context, event.id)
        if (event.reminderMinutes <= 0) return
        val triggerAt = event.startAt - event.reminderMinutes * 60_000L
        if (triggerAt <= System.currentTimeMillis()) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, event)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancel(context: Context, eventId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntentForId(context, eventId, "", 0L))
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationId(eventId))
    }

    fun show(context: Context, eventId: Long, title: String, startAt: Long) {
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            (eventId * 10 + 1).toInt(),
            Intent(context, MainActivity::class.java).apply {
                putExtra("open_app_id", "calendar")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismiss = PendingIntent.getBroadcast(
            context,
            (eventId * 10 + 2).toInt(),
            Intent(context, CalendarReminderReceiver::class.java).apply {
                action = ACTION_DISMISS
                putExtra(KEY_EVENT_ID, eventId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val time = if (startAt > 0L) {
            SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(startAt))
        } else ""
        val text = if (time.isNotBlank()) "Starts $time" else "Upcoming event"
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title.ifBlank { "Calendar event" })
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Dismiss", dismiss)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notificationId(eventId), notif)
    }

    private fun pendingIntent(context: Context, event: CalendarEventEntity): PendingIntent =
        pendingIntentForId(context, event.id, event.title, event.startAt)

    private fun pendingIntentForId(context: Context, eventId: Long, title: String, startAt: Long): PendingIntent {
        val intent = Intent(context, CalendarReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(KEY_EVENT_ID, eventId)
            putExtra(KEY_TITLE, title)
            putExtra(KEY_START_AT, startAt)
        }
        return PendingIntent.getBroadcast(
            context,
            (eventId * 10).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationId(eventId: Long): Int = (30_000L + (eventId % 20_000L)).toInt()
}

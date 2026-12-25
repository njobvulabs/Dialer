package com.whatsgo2.app.core.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.whatsgo2.app.MainActivity
import com.whatsgo2.app.R

/** One notification per chat, listing its latest unseen messages. */
object MessageNotifications {
    private const val CHANNEL = "messages"
    private const val ID = 4101
    private const val MAX_LINES = 6

    private val chats = HashMap<String, ArrayDeque<String>>()

    @Synchronized
    fun show(context: Context, chatJid: String, title: String, line: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.ui_notifications), NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val lines = chats.getOrPut(chatJid) { ArrayDeque() }
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val style = NotificationCompat.InboxStyle().also { style -> lines.forEach(style::addLine) }
        NotificationManagerCompat.from(context).notify(
            chatJid, ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title)
                .setContentText(line)
                .setStyle(style)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .build()
        )
    }

    @Synchronized
    fun cancel(context: Context, chatJid: String) {
        chats.remove(chatJid)
        NotificationManagerCompat.from(context).cancel(chatJid, ID)
    }

    @Synchronized
    fun cancelAll(context: Context) {
        chats.keys.toList().forEach { cancel(context, it) }
    }
}

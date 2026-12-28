package com.whatsgo2.app.core.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.RemoteInput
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
    private const val PICTURE_SIZE = 384

    private val chats = HashMap<String, ArrayDeque<String>>()

    @Synchronized
    fun show(context: Context, chatJid: String, title: String, line: String, picturePath: String? = null) {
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
            context, 0,
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_CHAT)
                .setData(Uri.fromParts("chat", chatJid, null))
                .putExtra(EXTRA_CHAT, chatJid)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val picture = picturePath?.let(::roundPicture)
        NotificationManagerCompat.from(context).notify(
            chatJid, ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(com.whatsgo2.app.R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(line)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(body(context, title, line, 1, picture))
                .setCustomBigContentView(body(context, title, lines.joinToString("\n"), MAX_LINES, picture))
                .addAction(replyAction(context, chatJid, title))
                .addAction(markReadAction(context, chatJid))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .build()
        )
    }

    private fun body(context: Context, title: String, text: String, maxLines: Int, picture: Bitmap?) =
        RemoteViews(context.packageName, R.layout.notification_message).apply {
            setTextViewText(R.id.notification_title, title)
            setTextViewText(R.id.notification_body, text)
            setInt(R.id.notification_body, "setMaxLines", maxLines)
            if (picture != null) setImageViewBitmap(R.id.notification_picture, picture)
            else setViewVisibility(R.id.notification_picture, View.GONE)
        }

    private fun actionIntent(context: Context, action: String, chatJid: String) =
        Intent(context, NotificationActionService::class.java)
            .setAction(action)
            .setData(Uri.fromParts("chat", chatJid, null))
            .putExtra(EXTRA_CHAT, chatJid)

    private fun replyAction(context: Context, chatJid: String, title: String): NotificationCompat.Action {
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val send = PendingIntent.getService(
            context, 0, actionIntent(context, ACTION_REPLY, chatJid).putExtra(EXTRA_TITLE, title),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable
        )
        val label = context.getString(R.string.notification_reply)
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, label, send)
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(label).build())
            .setAllowGeneratedReplies(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun markReadAction(context: Context, chatJid: String): NotificationCompat.Action {
        val mark = PendingIntent.getService(
            context, 0, actionIntent(context, ACTION_MARK_READ, chatJid), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view, context.getString(R.string.notification_mark_read), mark
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
    }

    internal fun roundPicture(path: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / PICTURE_SIZE).coerceAtLeast(1)
        }
        val source = BitmapFactory.decodeFile(path, options) ?: return null
        val side = minOf(source.width, source.height)
        val round = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setTranslate((side - source.width) / 2f, (side - source.height) / 2f) })
            }
        }
        Canvas(round).drawCircle(side / 2f, side / 2f, side / 2f, paint)
        round
    }.getOrNull()

    @Synchronized
    fun cancel(context: Context, chatJid: String) {
        chats.remove(chatJid)
        NotificationManagerCompat.from(context).cancel(chatJid, ID)
    }

    @Synchronized
    fun cancelAll(context: Context) {
        chats.clear()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == ID }.forEach { manager.cancel(it.tag, ID) }
    }
}

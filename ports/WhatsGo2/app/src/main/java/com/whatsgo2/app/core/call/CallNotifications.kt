package com.whatsgo2.app.core.call

import com.whatsgo2.app.R

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.whatsgo2.app.MainActivity

object CallNotifications {
    const val NOTIFICATION_ID = 7001
    private const val MISSED_ID = 7002
    private const val VOICEMAIL_ID = 7003
    private const val RECORDING_ID = 7004
    private const val CH_INCOMING = "call_incoming_silent"
    private const val CH_ONGOING = "call_ongoing"
    private const val CH_MISSED = "call_missed"

    const val ACTION_OPEN_CALL = "com.whatsgo2.app.action.OPEN_CALL"
    const val ACTION_OPEN_VOICEMAIL = "com.whatsgo2.app.action.OPEN_VOICEMAIL"
    const val ACTION_END = "com.whatsgo2.app.action.CALL_END"
    const val ACTION_MUTE = "com.whatsgo2.app.action.CALL_MUTE"
    const val ACTION_TAKE_OVER = "com.whatsgo2.app.action.CALL_TAKE_OVER"
    const val ACTION_ANSWER = "com.whatsgo2.app.action.CALL_ANSWER"
    const val ACTION_DECLINE = "com.whatsgo2.app.action.CALL_DECLINE"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_INCOMING, ctx.getString(R.string.ui_incoming_calls), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)          // CallTones rings and vibrates
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, ctx.getString(R.string.ui_ongoing_calls), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_MISSED, ctx.getString(R.string.ui_missed_calls), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun build(ctx: Context, s: CallUiState): Notification {
        ensureChannels(ctx)
        val person = Person.Builder()
            .setName(s.displayName)
            .setImportant(true)
            .apply { avatarIcon(s.avatarPath)?.let(::setIcon) }
            .build()
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .setAction(ACTION_OPEN_CALL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val kind = if (s.isVideo) "video" else "voice"

        val b: NotificationCompat.Builder
        if (s.stage == CallStage.INCOMING) {
            b = NotificationCompat.Builder(ctx, CH_INCOMING)
                .setStyle(
                    NotificationCompat.CallStyle.forIncomingCall(
                        person, servicePi(ctx, ACTION_DECLINE, 3, s.callId), servicePi(ctx, ACTION_ANSWER, 4, s.callId)
                    )
                )
                .setContentText(ctx.getString(R.string.ui_incoming_whatsgo_x_call, kind))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .apply {
                    val allowed = com.whatsgo2.app.core.CallPrefs.fullScreen && (Build.VERSION.SDK_INT < 34 ||
                        ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
                    if (allowed) setFullScreenIntent(open, true)
                }
        } else {
            b = NotificationCompat.Builder(ctx, CH_ONGOING)
                .setStyle(NotificationCompat.CallStyle.forOngoingCall(person, servicePi(ctx, ACTION_END, 1, s.callId)))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(
                    if (s.voicemail) NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_call,
                        ctx.getString(R.string.voicemail_take_over),
                        servicePi(ctx, ACTION_TAKE_OVER, 5, s.callId)
                    ).build()
                    else NotificationCompat.Action.Builder(
                        android.R.drawable.ic_btn_speak_now,
                        if (s.muted) "Unmute" else "Mute",
                        servicePi(ctx, ACTION_MUTE, 2, s.callId)
                    ).build()
                )
            if (s.stage == CallStage.ACTIVE) {
                b.setUsesChronometer(true).setShowWhen(true).setWhen(s.activeSinceWall)
                b.setContentText(
                    if (s.voicemail) ctx.getString(R.string.voicemail_taking_message)
                    else if (s.recording) ctx.getString(R.string.call_recording_status)
                    else if (s.reconnecting) ctx.getString(R.string.ui_reconnecting) else ctx.getString(R.string.ui_ongoing_whatsgo_x_call, kind)
                )
            } else {
                b.setContentText(
                    when (s.stage) {
                        CallStage.CALLING -> ctx.getString(R.string.ui_calling)
                        CallStage.RINGING -> ctx.getString(R.string.ui_ringing)
                        else -> ctx.getString(R.string.ui_connecting)
                    }
                )
            }
        }
        b.setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(s.stage != CallStage.INCOMING)
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val n = b.build()
        return n
    }

    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, s: CallUiState) {
        if (!canNotify(ctx)) return
        NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, build(ctx, s))
    }

    @SuppressLint("MissingPermission")
    fun showMissed(ctx: Context, name: String) {
        if (!canNotify(ctx) || !com.whatsgo2.app.core.CallPrefs.missedAlert) return
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 5, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        NotificationManagerCompat.from(ctx).notify(
            MISSED_ID,
            NotificationCompat.Builder(ctx, CH_MISSED)
                .setSmallIcon(android.R.drawable.sym_call_missed)
                .setContentTitle(ctx.getString(R.string.ui_missed_call))
                .setContentText(name)
                .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }

    @SuppressLint("MissingPermission")
    fun showVoicemail(ctx: Context, name: String, seconds: Int) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 6, Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN_VOICEMAIL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        NotificationManagerCompat.from(ctx).notify(
            VOICEMAIL_ID,
            NotificationCompat.Builder(ctx, CH_MISSED)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(ctx.getString(R.string.voicemail_notification_title, name))
                .setContentText(ctx.getString(R.string.voicemail_notification_body, android.text.format.DateUtils.formatElapsedTime(seconds.toLong())))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }

    @SuppressLint("MissingPermission")
    fun showRecordingSaved(ctx: Context, name: String) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 7, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        NotificationManagerCompat.from(ctx).notify(
            RECORDING_ID,
            NotificationCompat.Builder(ctx, CH_MISSED)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(ctx.getString(R.string.call_recording_saved_title, name))
                .setContentText(ctx.getString(R.string.call_recording_saved_body))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }

    fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)

    private fun canNotify(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    const val EXTRA_CALL_ID = "com.whatsgo2.app.extra.CALL_ID"

    private fun servicePi(ctx: Context, action: String, code: Int, callId: String?): PendingIntent {
        val i = Intent(ctx, CallService::class.java).setAction(action)
            .setData(Uri.parse("whatsgo2://call/${Uri.encode(callId ?: "")}/$code"))
            .putExtra(EXTRA_CALL_ID, callId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(ctx, code, i, flags)
        else PendingIntent.getService(ctx, code, i, flags)
    }

    private fun avatarIcon(path: String?): IconCompat? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            com.whatsgo2.app.core.background.MessageNotifications.roundPicture(path)?.let(IconCompat::createWithBitmap)
        }.getOrNull()
    }
}

package com.whatsgo2.app.core.background

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.RemoteInput
import com.whatsgo2.app.R
import com.whatsgo2.app.session.getSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val ACTION_OPEN_CHAT = "com.whatsgo2.app.notification.OPEN_CHAT"
internal const val ACTION_REPLY = "com.whatsgo2.app.notification.REPLY"
internal const val ACTION_MARK_READ = "com.whatsgo2.app.notification.MARK_READ"
internal const val EXTRA_CHAT = "chat"
internal const val EXTRA_TITLE = "title"
internal const val KEY_REPLY = "reply"
private const val WAKE_LOCK_MILLIS = 90_000L

class NotificationActionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = 0
    private var latestStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStart = startId
        val chat = intent?.getStringExtra(EXTRA_CHAT)
        val reply = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(KEY_REPLY)?.toString()
        val action = intent?.action
        if (chat == null || (action == ACTION_REPLY && reply.isNullOrBlank())) {
            if (running == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "whatsgo2:notification")
            .apply { acquire(WAKE_LOCK_MILLIS) }
        MessageNotifications.cancel(this, chat)
        running++
        val app = applicationContext
        scope.launch {
            val done = runCatching {
                val session = getSession(app)
                check(session.isLoggedIn()) { "not linked" }
                if (action == ACTION_REPLY) session.replyFromNotification(chat, reply.orEmpty())
                else {
                    session.markReadFromNotification(chat)
                    true
                }
            }
                .onFailure { Log.w("NotificationAction", "action failed: ${it.message}") }
                .getOrDefault(false)
            if (!done && action == ACTION_REPLY) {
                MessageNotifications.show(app, chat, title, app.getString(R.string.notification_reply_failed))
            }
            withContext(Dispatchers.Main) {
                if (wakeLock.isHeld) wakeLock.release()
                if (--running == 0) stopSelf(latestStart)
            }
        }
        return START_NOT_STICKY
    }
}

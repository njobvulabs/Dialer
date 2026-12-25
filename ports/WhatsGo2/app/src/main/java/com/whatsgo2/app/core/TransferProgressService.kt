package com.whatsgo2.app.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.whatsgo2.app.MainActivity
import com.whatsgo2.app.R
import com.whatsgo2.app.session.getSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * One ongoing notification while media transfers (uploads or downloads) are in flight. Running as a
 * foreground service keeps the process alive, so transfers finish after you leave or swipe away the
 * app. Driven entirely by a progress map (id -> percent); stops itself when the map empties.
 */
abstract class TransferProgressService : Service() {

    protected abstract val channelId: String
    protected abstract val channelNameRes: Int
    protected abstract val notificationId: Int
    protected abstract val cancelAction: String
    protected abstract val smallIcon: Int
    protected abstract fun progress(session: ChatSession): StateFlow<Map<String, Int>>
    protected abstract fun cancelAll(session: ChatSession)
    /** Bytes in each transfer, by the ids of [progress]. */
    protected abstract fun sizes(session: ChatSession): Map<String, Long>
    protected abstract fun title(count: Int): String

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var lastNotifyAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val session = getSession(applicationContext)

        if (intent?.action == cancelAction) {
            cancelAll(session)
            return START_NOT_STICKY
        }

        createChannel()
        ServiceCompat.startForeground(
            this, notificationId, build(progress(session).value),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )

        if (job?.isActive != true) {
            job = scope.launch {
                progress(session).collectLatest { m ->
                    if (m.isEmpty()) {
                        delay(800)          // a new transfer within 800 ms cancels this
                        shutDown()
                    } else {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastNotifyAt >= 400) {   // notify() is rate limited
                            lastNotifyAt = now
                            nm().notify(notificationId, build(m))
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) = shutDown()

    private fun shutDown() {
        job = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun nm() = getSystemService(NotificationManager::class.java)

    private fun build(m: Map<String, Int>): Notification {
        val n = m.size
        // weighted by size once every file's size is known
        val bytes = transferred(m)
        val avg = when {
            bytes != null -> (bytes.first * 100 / bytes.second).toInt()
            n == 0 -> 0
            else -> m.values.sum() / n
        }

        val open = PendingIntent.getActivity(
            this, notificationId,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancel = PendingIntent.getService(
            this, notificationId + 1,
            Intent(this, this::class.java).setAction(cancelAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title(n.coerceAtLeast(1)))
            .setContentText(
                if (avg > 0) listOfNotNull("$avg%", bytes?.let { bytesLabel(this, it.first, it.second) })
                    .joinToString(" · ")
                else getString(R.string.ui_preparing)
            )
            .setProgress(100, avg, avg == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, getString(R.string.ui_cancel), cancel)
            .build()
    }

    /** Bytes done and in all for the transfers in [m], or null when that isn't known. */
    private fun transferred(m: Map<String, Int>): Pair<Long, Long>? {
        val sizes = sizes(getSession(applicationContext))
        var done = 0L
        var total = 0L
        for ((id, percent) in m) {
            val size = sizes[id] ?: return null
            done += size * percent / 100
            total += size
        }
        return if (total > 0) done to total else null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = nm()
        if (nm.getNotificationChannel(channelId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, getString(channelNameRes), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    companion object {
        internal fun start(context: Context, service: Class<out TransferProgressService>) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, service))
            }.onFailure { android.util.Log.w("TransferProgress", "start ${service.simpleName} failed", it) }
        }
    }
}

/** Notification for media uploads. Driven by [ChatSession.uploadProgress]. */
class SendProgressService : TransferProgressService() {
    override val channelId = "send_progress"
    override val channelNameRes = R.string.ui_sending_media
    override val notificationId = 4401
    override val cancelAction = "com.whatsgo2.app.action.CANCEL_ALL_UPLOADS"
    override val smallIcon = android.R.drawable.stat_sys_upload
    override fun progress(session: ChatSession) = session.uploadProgress
    override fun sizes(session: ChatSession) = session.uploadSizes
    override fun cancelAll(session: ChatSession) = session.cancelAllUploads()
    override fun title(count: Int): String =
        if (count <= 1) getString(R.string.ui_sending_file)
        else resources.getQuantityString(R.plurals.ui_sending_files, count, count)

    companion object {
        fun start(context: Context) = start(context, SendProgressService::class.java)
    }
}

/** Notification for media downloads. Driven by [ChatSession.downloadProgress]. */
class DownloadProgressService : TransferProgressService() {
    override val channelId = "download_progress"
    override val channelNameRes = R.string.ui_downloading_media
    override val notificationId = 4411
    override val cancelAction = "com.whatsgo2.app.action.CANCEL_ALL_DOWNLOADS"
    override val smallIcon = android.R.drawable.stat_sys_download
    override fun progress(session: ChatSession) = session.downloadProgress
    override fun sizes(session: ChatSession) = session.downloadSizes
    override fun cancelAll(session: ChatSession) = session.cancelAllDownloads()
    override fun title(count: Int): String =
        if (count <= 1) getString(R.string.ui_downloading_file)
        else resources.getQuantityString(R.plurals.ui_downloading_files, count, count)

    companion object {
        fun start(context: Context) = start(context, DownloadProgressService::class.java)
    }
}

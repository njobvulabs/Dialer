package com.whatsgo2.app.core.background

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.whatsgo2.app.MainActivity
import com.whatsgo2.app.R
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.session.getSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Setting: stay connected after the app is closed, and notify about new messages. Off by default. */
const val BACKGROUND_MESSAGES_KEY = "background_messages"

/** Keeps the process and its connection alive while the setting is on. */
class ConnectionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.background_channel), NotificationManager.IMPORTANCE_MIN)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(com.whatsgo2.app.R.drawable.ic_notification)
            .setContentTitle(getString(R.string.background_running))
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        // unlike dataSync, this type has no daily time limit
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        )
        if (!started) {
            started = true
            scope.launch {
                runCatching {
                    val session = getSession(applicationContext)
                    if (!session.isLoggedIn()) return@runCatching stopSelf()
                    // incoming calls ring even if the app was never opened
                    CallManager.attach(applicationContext, session)
                    session.setStayConnected(true)
                    session.reconnectIfNeeded()
                    session.authState.collect { if (it is LoginEvent.LoggedOut) stopSelf() }
                }.onFailure {
                    Log.w("ConnectionService", "could not stay connected", it)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        com.whatsgo2.app.di.appContainer(this).sessionManager.opened()?.setStayConnected(false)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "background_connection"
        private const val NOTIFICATION_ID = 4100

        fun start(context: Context) {
            // Android may refuse a start from the background; the next app launch tries again
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ConnectionService::class.java)) }
                .onFailure { Log.w("ConnectionService", "not started: ${it.message}") }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ConnectionService::class.java))
        }

        suspend fun startIfEnabled(context: Context) {
            if (SettingsRepository(context.applicationContext).getBoolean(BACKGROUND_MESSAGES_KEY)) start(context)
        }
    }
}

/** Brings the connection back after the phone restarts or the app is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ConnectionService.startIfEnabled(context.applicationContext)
            } finally {
                result.finish()
            }
        }
    }
}

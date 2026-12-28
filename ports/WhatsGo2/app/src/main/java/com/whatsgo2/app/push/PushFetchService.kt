package com.whatsgo2.app.push

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.whatsgo2.app.session.getSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal const val EXTRA_PN = "pn"
private const val WAKE_LOCK_MILLIS = 60_000L

internal object PushFetch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun holdAwake(context: Context) {
        val lock = wakeLock ?: context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "whatsgo2:push")
            .also { wakeLock = it }
        lock.acquire(WAKE_LOCK_MILLIS)
    }

    @Synchronized
    private fun letSleep() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    suspend fun fetch(context: Context, pn: String): Boolean {
        val started = SystemClock.elapsedRealtime()
        fun elapsed() = SystemClock.elapsedRealtime() - started
        return runCatching {
            val session = getSession(context)
            if (session.isLoggedIn()) session.fetchOnPush(pn) else 0L
        }
            .onSuccess { PushLog.write(context, "fetch done: messages=$it ms=${elapsed()}") }
            .onFailure { PushLog.write(context, "fetch failed: ms=${elapsed()} ${it.message}") }
            .isSuccess
    }

    fun start(context: Context, pn: String, limitMillis: Long? = null, done: suspend () -> Unit) {
        val work = scope.launch {
            if (fetch(context, pn)) PushRetry.cancel(context) else PushRetry.schedule(context)
            letSleep()
        }
        scope.launch {
            if (limitMillis == null) work.join() else withTimeoutOrNull(limitMillis) { work.join() }
            done()
        }
    }
}

class PushFetchService : Service() {
    private var running = 0
    private var latestStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running++
        latestStart = startId
        PushFetch.start(applicationContext, intent?.getStringExtra(EXTRA_PN).orEmpty()) {
            withContext(Dispatchers.Main) {
                if (--running == 0) stopSelf(latestStart)
            }
        }
        return START_NOT_STICKY
    }
}

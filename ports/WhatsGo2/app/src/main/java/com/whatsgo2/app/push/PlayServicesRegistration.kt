package com.whatsgo2.app.push

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

private const val PLAY_SERVICES = "com.google.android.gms"
private const val ACTION_REGISTER = "com.google.android.c2dm.intent.REGISTER"
private const val REQUEST_WITH_REPLY = 1
private const val TIMEOUT_MILLIS = 30_000L

internal object PlayServicesRegistration {
    private val requestIds = AtomicInteger()

    suspend fun send(context: Context, request: Bundle): Bundle = withTimeout(TIMEOUT_MILLIS) {
        suspendCancellableCoroutine { waiting ->
            val app = context.applicationContext
            val id = requestIds.incrementAndGet()
            val finished = AtomicBoolean(false)
            var connection: ServiceConnection? = null

            fun release() {
                connection?.let { runCatching { app.unbindService(it) } }
            }

            fun finish(reply: Bundle?, failure: String) {
                if (!finished.compareAndSet(false, true)) return
                release()
                if (reply != null) waiting.resume(reply) else waiting.resumeWithException(IOException(failure))
            }

            val replies = Messenger(Handler(Looper.getMainLooper()) { message ->
                if (message.arg1 == id) finish(message.data.getBundle("data"), "empty reply from Play Services")
                true
            })

            val bound = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    val message = Message.obtain().apply {
                        what = REQUEST_WITH_REPLY
                        arg1 = id
                        replyTo = replies
                        data = Bundle().apply {
                            putBoolean("oneWay", false)
                            putString("pkg", app.packageName)
                            putBundle("data", request)
                        }
                    }
                    runCatching { Messenger(binder).send(message) }
                        .onFailure { finish(null, "could not reach Play Services") }
                }

                override fun onServiceDisconnected(name: ComponentName) = finish(null, "Play Services disconnected")

                override fun onNullBinding(name: ComponentName) = finish(null, "Play Services refused the connection")
            }
            connection = bound
            waiting.invokeOnCancellation { release() }

            val intent = Intent(ACTION_REGISTER).setPackage(PLAY_SERVICES)
            val started = runCatching { app.bindService(intent, bound, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
            if (!started) finish(null, "Play Services is not available")
        }
    }
}

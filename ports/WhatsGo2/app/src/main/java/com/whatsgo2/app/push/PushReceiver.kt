package com.whatsgo2.app.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock

private const val ACTION_RECEIVE = "com.google.android.c2dm.intent.RECEIVE"
private const val FALLBACK_LIMIT_MILLIS = 5_000L

class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RECEIVE) return
        val extras = intent.extras ?: return
        if (extras.getString("from") != WHATSAPP_SENDER || !PushSetup.isEnabled(context)) return
        val processAge = if (Build.VERSION.SDK_INT >= 24) {
            SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        } else -1L
        val app = context.applicationContext
        val pn = extras.getString("pn").orEmpty()
        val sentAt = extras.getLong("google.sent_time")
        PushLog.write(
            app,
            "push received: delayMs=${if (sentAt > 0) System.currentTimeMillis() - sentAt else -1} " +
                "processAgeMs=$processAge idle=${app.getSystemService(PowerManager::class.java).isDeviceIdleMode} " +
                "priority=${extras.getString("google.delivered_priority")}/${extras.getString("google.original_priority")}"
        )
        PushFetch.holdAwake(app)
        runCatching { checkNotNull(app.startService(Intent(app, PushFetchService::class.java).putExtra(EXTRA_PN, pn))) }
            .onFailure {
                PushLog.write(app, "fetch service refused, fetching in the receiver: ${it.javaClass.simpleName}")
                val pending = goAsync()
                PushFetch.start(app, pn, FALLBACK_LIMIT_MILLIS) { pending.finish() }
            }
    }
}

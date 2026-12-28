package com.whatsgo2.app.push

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import com.whatsgo2.app.R
import com.whatsgo2.app.core.background.BACKGROUND_MESSAGES_KEY
import com.whatsgo2.app.core.background.ConnectionService
import com.whatsgo2.app.core.background.PUSH_MESSAGES_KEY
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.session.getSession
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal const val PUSH_TAG = "WhatsGo2Push"
internal const val WHATSAPP_SENDER = "293955441834"
private const val PREFS = "whatsgo2_push"
private const val ENABLED = "enabled"
private const val TOKEN_HASH = "token_hash"
private const val UPLOADED_AT = "uploaded_at"
private const val UPLOAD_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
private const val CONNECT_TIMEOUT_MILLIS = 60_000L

object PushSetup {
    val supported = false // disabled in NJ-Dialer port (no GMS/FCM wiring)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val enabling = AtomicBoolean(false)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal fun isEnabled(context: Context) = supported && prefs(context).getBoolean(ENABLED, false)

    fun enableForCalls(context: Context, userAction: Boolean) {
        val app = context.applicationContext
        if (!supported) return
        if (isEnabled(app)) { PushLog.write(app, "push for calls: already on"); return }
        if (enabling.get()) { PushLog.write(app, "push for calls: setup already running"); return }
        val auto = app.getSharedPreferences("whatsgo2_push_auto", Context.MODE_PRIVATE)
        if (!userAction && auto.getBoolean("tried", false)) { PushLog.write(app, "push for calls: skipped, tried before"); return }
        if (!getSession(app).isLoggedIn()) { PushLog.write(app, "push for calls: not linked yet"); return }
        auto.edit().putBoolean("tried", true).apply()
        PushLog.write(app, "push for calls: turning on")
        android.os.Handler(android.os.Looper.getMainLooper()).post { enable(app) }
    }

    fun enable(context: Context) {
        if (!enabling.compareAndSet(false, true)) return
        Toast.makeText(context.applicationContext, R.string.push_setting_up, Toast.LENGTH_SHORT).show()
        run(context.applicationContext, ::turnOn)
    }

    private suspend fun turnOn(app: Context) {
        runCatching { register(app, force = true) }
            .onSuccess {
                prefs(app).edit().putBoolean(ENABLED, true).apply()
                val settings = SettingsRepository(app)
                settings.setBoolean(BACKGROUND_MESSAGES_KEY, false)
                settings.setBoolean(PUSH_MESSAGES_KEY, true)
                ConnectionService.stop(app)
                PushLog.write(app, "push turned on")
            }
            .onFailure {
                app.getSharedPreferences("whatsgo2_push_auto", Context.MODE_PRIVATE).edit().remove("tried").apply()
                PushLog.write(app, "push setup failed: ${it.message}")
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, R.string.push_setup_failed, Toast.LENGTH_LONG).show()
                }
            }
        enabling.set(false)
    }

    fun disable(context: Context) = run(context.applicationContext) { app ->
        val wasEnabled = isEnabled(app)
        prefs(app).edit().clear().apply()
        PushRetry.cancel(app)
        SettingsRepository(app).setBoolean(PUSH_MESSAGES_KEY, false)
        if (wasEnabled) unregister(app)
    }

    fun refresh(context: Context) = run(context.applicationContext) { app ->
        if (!isEnabled(app)) return@run
        runCatching { register(app, force = false) }
            .onFailure { PushLog.write(app, "push refresh failed: ${it.message}") }
    }

    fun forget(context: Context) {
        val app = context.applicationContext
        val wasEnabled = isEnabled(app)
        prefs(app).edit().clear().commit()
        PushRetry.cancel(app)
        if (wasEnabled) run(app) { unregister(it) }
    }

    private fun run(context: Context, work: suspend (Context) -> Unit) {
        scope.launch { mutex.withLock { work(context) } }
    }

    private suspend fun register(context: Context, force: Boolean) {
        val session = getSession(context)
        check(session.isLoggedIn()) { "not linked" }
        val reply = ask(context, delete = false)
        val token = reply.getString("registration_id")
        check(!token.isNullOrEmpty()) { "Google refused: ${reply.getString("error") ?: "no token"}" }
        val hash = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val prefs = prefs(context)
        val age = System.currentTimeMillis() - prefs.getLong(UPLOADED_AT, 0L)
        if (!force && hash == prefs.getString(TOKEN_HASH, null) && age in 0 until UPLOAD_INTERVAL_MILLIS) return
        session.reconnectIfNeeded()
        withTimeout(CONNECT_TIMEOUT_MILLIS) { session.connectionState.first { it.state == "connected" } }
        session.registerPushToken(token)
        prefs.edit().putString(TOKEN_HASH, hash).putLong(UPLOADED_AT, System.currentTimeMillis()).apply()
        PushLog.write(context, "token registered with WhatsApp")
    }

    private suspend fun unregister(context: Context) {
        runCatching { ask(context, delete = true) }
            .onSuccess { reply ->
                val error = reply.getString("error")
                PushLog.write(
                    context,
                    if (error != null) "token deletion refused: $error"
                    else "token deletion returned no error: reply=${reply.keySet().sorted()}"
                )
            }
            .onFailure { PushLog.write(context, "token deletion failed: ${it.message}") }
    }

    private suspend fun ask(context: Context, delete: Boolean): Bundle {
        val request = Bundle().apply {
            putString("sender", WHATSAPP_SENDER)
            putString("subtype", WHATSAPP_SENDER)
            putString("scope", "GCM")
            if (delete) putString("delete", "1")
        }
        return PlayServicesRegistration.send(context, request)
    }
}

package com.whatsgo2.app.session

import com.whatsgo2.app.core.finishPendingWipe
import android.content.Context
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.di.AppContainer
import com.whatsgo2.app.di.appContainer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object LoggedOut : SessionState
    data object Pairing : SessionState
    data object Connecting : SessionState
    data object Connected : SessionState
    data class Disconnected(val reason: String) : SessionState
    data class Banned(val reason: String) : SessionState
}

/** Owns the engine session across activities and service starts. */
class SessionManager(private val context: Context, private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<SessionState>(SessionState.LoggedOut)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    @Volatile private var current: ChatSession? = null
    private var authJob: Job? = null
    private var connectionJob: Job? = null
    private var eventsJob: Job? = null

    /** The session if one is open, without opening it. */
    fun opened(): ChatSession? = current

    fun get(): ChatSession = current ?: synchronized(this) {
        current ?: run { finishPendingWipe(context) }.let { ChatSession(
            File(context.filesDir, "whatsgo2.db").absolutePath,
            context,
            container.httpClient,
            this::invalidate
        ) }.also { session ->
            current = session
            _state.value = if (session.isLoggedIn()) SessionState.Connecting else SessionState.LoggedOut
            authJob = scope.launch {
                session.authState.collect { event ->
                    when (event) {
                        LoginEvent.Connected -> _state.value = SessionState.Connected
                        is LoginEvent.LoggedOut -> _state.value = SessionState.LoggedOut
                        else -> Unit
                    }
                }
            }
            eventsJob = scope.launch {
                session.events.collect { event ->
                    when (event) {
                        is LoginEvent.QrReady, is LoginEvent.PairingReady -> _state.value = SessionState.Pairing
                        else -> Unit
                    }
                }
            }
            connectionJob = scope.launch {
                session.connectionState.collect { state ->
                    when (state.state) {
                        "connected" -> _state.value = SessionState.Connected
                        "banned", "temporary_ban" -> _state.value = SessionState.Banned(state.reason)
                        "disconnected", "connection_failed", "stream_replaced", "client_outdated" ->
                            if (_state.value != SessionState.LoggedOut) _state.value = SessionState.Disconnected(state.reason)
                        "logged_out" -> _state.value = SessionState.LoggedOut
                    }
                }
            }
        }
    }

    fun invalidate(session: ChatSession) = synchronized(this) {
        if (current !== session) return@synchronized
        authJob?.cancel()
        eventsJob?.cancel()
        connectionJob?.cancel()
        current = null
        _state.value = SessionState.LoggedOut
    }
}

fun getSession(context: Context): ChatSession = appContainer(context).sessionManager.get()

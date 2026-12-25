package com.whatsgo2.app.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

private const val FIRST_RETRY_MILLIS = 1_000L
private const val MAX_RETRY_MILLIS = 10_000L

/** A dropped or never opened socket. Bans, replaced sessions and the like must not be retried. */
internal fun EngineConnectionState.isRetryable(): Boolean =
    state == "disconnected" && (reason.isEmpty() || reason == "socket_closed")

/**
 * Runs while the app is on screen: connects as soon as the socket is down, then retries at short
 * intervals until it is back. The engine's own retry delay keeps growing while Android blocks the
 * network in the background, which would leave the app offline after the user returns.
 */
internal suspend fun keepConnected(
    connection: Flow<EngineConnectionState>,
    isLoggedIn: () -> Boolean,
    reconnect: () -> Unit,
    wait: suspend (Long) -> Unit = { delay(it) }
) {
    // collectLatest stops the retries as soon as the state changes, for example to connected.
    connection.collectLatest { current ->
        if (!current.isRetryable()) return@collectLatest
        var pause = FIRST_RETRY_MILLIS
        while (isLoggedIn()) {
            reconnect()
            wait(pause)
            pause = (pause * 2).coerceAtMost(MAX_RETRY_MILLIS)
        }
    }
}

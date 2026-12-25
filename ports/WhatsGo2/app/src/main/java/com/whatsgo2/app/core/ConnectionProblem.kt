package com.whatsgo2.app.core

import com.whatsgo2.app.R

/** What to tell a linked person when the connection was refused and is not being retried. */
internal fun EngineConnectionState.problemMessage(): Int? = when {
    state == "banned" -> R.string.connection_banned
    state == "client_outdated" -> R.string.connection_outdated
    state == "disconnected" && reason == "stream_replaced" -> R.string.connection_replaced
    state == "connection_failed" -> R.string.connection_refused
    else -> null
}

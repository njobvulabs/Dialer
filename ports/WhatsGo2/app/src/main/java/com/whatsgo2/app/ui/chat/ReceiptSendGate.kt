package com.whatsgo2.app.ui.chat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/** Lets one read receipt send run per chat at a time. */
class ReceiptSendGate {
    private val _sending = MutableStateFlow<Set<String>>(emptySet())

    /** The chats whose receipts are on their way. */
    val sending: StateFlow<Set<String>> = _sending.asStateFlow()

    /** Runs [send] unless one is already running for [chat]. False only when it ran and failed. */
    suspend fun run(chat: String, send: suspend () -> Boolean): Boolean {
        if (chat in _sending.getAndUpdate { it + chat }) return true
        return try {
            send()
        } finally {
            _sending.update { it - chat }
        }
    }
}

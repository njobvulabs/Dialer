package com.whatsgo2.app.core

/** What has been saved of the history sync that follows linking. */
data class HistoryImport(
    /** The furthest progress whose messages are all saved; null before the first part is. */
    val percent: Int? = null,
    val chats: Int = 0,
    val messages: Int = 0
)

/** Enough of the history is in for the chat list to be worth showing. */
internal const val HISTORY_READY_PERCENT = 40
/** How long to wait when the phone has sent no chats at all. */
internal const val HISTORY_EMPTY_WAIT_MS = 45_000L
/** The longest anyone waits, however far the sync got. */
internal const val HISTORY_MAX_WAIT_MS = 90_000L

/**
 * Whether to stop waiting and open the chats; the rest of the history keeps arriving there.
 * [waitedMs] is the time since linking.
 */
internal fun historyReadyToOpen(import: HistoryImport, waitedMs: Long): Boolean =
    (import.percent ?: 0) >= HISTORY_READY_PERCENT ||
        (import.chats == 0 && waitedMs >= HISTORY_EMPTY_WAIT_MS) ||
        waitedMs >= HISTORY_MAX_WAIT_MS

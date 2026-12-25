package com.whatsgo2.app.core

/** Setting: keep what a message said before it was edited. Off unless turned on. */
const val EDIT_HISTORY_KEY = "edit_history"

/** WhatsApp lets a sent message be changed for this long. */
const val EDIT_WINDOW_SEC = 15 * 60L
/** A channel post can be changed or deleted for much longer. */
const val CHANNEL_POST_WINDOW_SEC = 30 * 24 * 60 * 60L

fun editWindowSec(chatJid: String): Long =
    if (chatJid.endsWith("@newsletter")) CHANNEL_POST_WINDOW_SEC else EDIT_WINDOW_SEC

/**
 * Whether the words of a message can be changed, leaving the time limit aside: only a text
 * message, or the caption of a photo, video or document, that this account sent and that arrived.
 * In a channel only the text of a post can be changed.
 */
fun canEditContent(
    chatJid: String, messageId: String, fromMe: Boolean, isDeleted: Boolean, isForwarded: Boolean,
    status: String, mediaType: String?, caption: String?, hasEditSource: Boolean
): Boolean {
    if (!fromMe || isDeleted || isForwarded) return false
    if (messageId.startsWith("local_")) return false
    if (chatJid.endsWith("@newsletter") && mediaType != null) return false
    if (status != "sent" && status != "delivered" && status != "read") return false
    return when (mediaType) {
        null -> true
        "image", "video", "document" -> !caption.isNullOrBlank() && hasEditSource
        else -> false
    }
}

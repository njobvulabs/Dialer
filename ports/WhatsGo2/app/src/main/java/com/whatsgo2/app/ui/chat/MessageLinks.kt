package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult

/** A tappable part of a message: [start] until [end] in the text, opening [url]. */
internal data class MessageLink(val start: Int, val end: Int, val url: String)

// Endings accepted for an address typed without "http://" or "www.", so "file.txt" stays plain text.
private const val BARE_ENDINGS =
    "com|org|net|edu|gov|info|io|ai|app|dev|co|me|ly|gg|tv|xyz|in|uk|us|ca|au|de|fr|es|it|nl|ru|jp|br"

private const val HOST_LABEL = """[\p{L}\p{N}](?:[\p{L}\p{N}-]*[\p{L}\p{N}])?"""

// Groups are found by number: looking them up by name needs Android 8.
private const val EMAIL_GROUP = 1
private const val PHONE_GROUP = 4

private val LinkPattern = Regex(
    // an email address
    """([A-Za-z0-9._%+-]+@(?:$HOST_LABEL\.)+\p{L}{2,})""" +
        // an address with a scheme or "www."
        """|((?<![\p{L}\p{N}])(?:(?i:https?://)|(?i:www\.))[^\s<>"]+)""" +
        // a bare domain, optionally with a port and a path
        """|((?<![\p{L}\p{N}_@.\-/])(?:$HOST_LABEL\.)+(?:$BARE_ENDINGS)(?![\p{L}\p{N}_@\-]|\.[\p{L}\p{N}])""" +
        """(?::\d{1,5})?(?:[/?#][^\s<>"]*)?)""" +
        // something shaped like a phone number; phoneUrl decides whether it is one
        """|((?<![\p{L}\p{N}_@#=/\\+\-]|\d[.,:])(?:\+|\((?=\d))?\d+(?:(?:\)[ \-]?|[ \-]?\(|[ .\-])\d+)*""" +
        """(?![\p{L}\p{N}_@]|[.,:/]\d))"""
)

private val DatePrefix = Regex("""\d{4}-\d{1,2}-\d{1,2}.*|\d{1,2}-\d{1,2}-\d{4}.*""")
private val DigitRun = Regex("""\d+""")

private const val TRAILING_PUNCTUATION = ".,:;!?'*_~…。،"

/**
 * The web addresses, email addresses and phone numbers in [text], in order. Only ever yields http,
 * https, mailto and tel URLs.
 */
internal fun findLinks(text: String): List<MessageLink> = LinkPattern.findAll(text).mapNotNull { match ->
    val start = match.range.first
    if (match.groups[PHONE_GROUP] != null) {
        return@mapNotNull phoneUrl(match.value)?.let { MessageLink(start, match.range.last + 1, it) }
    }
    val value = trimLinkEnd(match.value)
    val url = when {
        match.groups[EMAIL_GROUP] != null -> "mailto:$value"
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true) -> {
            // schemes are case sensitive to Android's intent filters
            val scheme = value.substringBefore("://")
            val rest = value.substringAfter("://")
            if (rest.isEmpty()) return@mapNotNull null
            "${scheme.lowercase()}://$rest"
        }
        value.equals("www", ignoreCase = true) -> return@mapNotNull null
        else -> "https://$value"
    }
    MessageLink(start, start + value.length, url)
}.toList()

/**
 * The "tel:" URL for [raw], or null when it is more likely some other number. With a "+" it needs
 * 8 to 15 digits. Without one it needs 10 to 12, in no more than four groups.
 */
private fun phoneUrl(raw: String): String? {
    val international = raw.startsWith('+')
    // "(0)" is the trunk prefix, which is not dialled after a country code
    val dialled = if (international) raw.replace("(0)", "") else raw
    val digits = dialled.filter { it.isDigit() }
    if (international) return if (digits.length in 8..15) "tel:+$digits" else null
    val groups = DigitRun.findAll(raw).map { it.value }.toList()
    val plausible = digits.length in 10..12 && groups.size <= 4 && groups.last().length >= 3 &&
        '.' !in raw && !DatePrefix.matches(raw)
    return if (plausible) "tel:$digits" else null
}

/** Drops sentence punctuation and unmatched closing brackets from the end of an address. */
private fun trimLinkEnd(raw: String): String {
    var end = raw.length
    while (end > 0) {
        val last = raw[end - 1]
        val open = when (last) {
            ')' -> '('
            ']' -> '['
            '}' -> '{'
            else -> null
        }
        val drop = if (open == null) last in TRAILING_PUNCTUATION
        else raw.substring(0, end).let { part -> part.count { it == last } > part.count { it == open } }
        if (!drop) break
        end--
    }
    return raw.substring(0, end)
}

/** The link drawn under [position], or null when it falls on plain text or empty space. */
internal fun TextLayoutResult.linkAt(position: Offset, links: List<MessageLink>): MessageLink? =
    links.firstOrNull { link ->
        (link.start until link.end.coerceAtMost(layoutInput.text.length)).any { getBoundingBox(it).contains(position) }
    }

/**
 * Opens a link on tap while leaving long press to the message. Touches outside a link are not
 * consumed, so they still reach the bubble.
 */
internal fun Modifier.messageLinkTaps(
    links: List<MessageLink>,
    layout: () -> TextLayoutResult?,
    onOpen: (MessageLink) -> Unit,
    onLongPress: () -> Unit
): Modifier = if (links.isEmpty()) this else pointerInput(links, onOpen, onLongPress) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val link = layout()?.linkAt(down.position, links) ?: return@awaitEachGesture
        down.consume()
        // null: still held at the long-press time. A null change: cancelled by a scroll or swipe.
        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            Release(waitForUpOrCancellation())
        }
        if (released == null) {
            onLongPress()
            // swallow the rest of the press so lifting the finger does nothing more
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        } else released.up?.let {
            it.consume()
            onOpen(link)
        }
    }
}

private class Release(val up: PointerInputChange?)

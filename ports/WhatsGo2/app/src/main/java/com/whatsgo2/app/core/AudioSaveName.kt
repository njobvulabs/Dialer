package com.whatsgo2.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** File systems limit a name to 255 bytes; these leave room for the extension and a "(1)". */
private const val SENDER_BYTES = 60
private const val TITLE_BYTES = 140

private val UnsafeNameCharacters = Regex("""[^\p{L}\p{M}\p{N}._ ()+\-]""")

/**
 * The name, without an extension, that saved audio gets: who sent it, then the file's own name.
 * Audio without one, as every voice note is, is named by [kind] and when it was sent.
 */
internal fun audioSaveName(sender: String, fileName: String?, kind: String, timestampSec: Long): String {
    // both parts were chosen by someone else, so neither may name a folder or hide the file
    fun clean(text: String, bytes: Int) = text.replace('/', '_').replace(UnsafeNameCharacters, "_")
        .trim(' ', '.', '_').takeUtf8(bytes).trim(' ', '.')
    val own = fileName?.substringAfterLast('/')?.let { name ->
        clean(if ('.' in name) name.substringBeforeLast('.') else name, TITLE_BYTES)
    }?.takeIf { it.isNotEmpty() }
    val title = own ?: clean(
        "$kind ${SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(timestampSec * 1000))}",
        TITLE_BYTES
    )
    return listOf(clean(sender, SENDER_BYTES), title).filter { it.isNotEmpty() }.joinToString(" - ")
}

/** The longest start of this text that fits in [bytes] of UTF-8, without splitting a character. */
private fun String.takeUtf8(bytes: Int): String {
    var used = 0
    var end = 0
    while (end < length) {
        val point = codePointAt(end)
        used += when {
            point < 0x80 -> 1
            point < 0x800 -> 2
            point < 0x10000 -> 3
            else -> 4
        }
        if (used > bytes) break
        end += Character.charCount(point)
    }
    return substring(0, end)
}

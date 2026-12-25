package com.whatsgo2.app.ui.chat

private const val JOINER = 0x200D
private const val EMOJI_STYLE = 0xFE0F
private const val KEYCAP = 0x20E3
private const val TAG_END = 0xE007F
private val FLAG_LETTERS = 0x1F1E6..0x1F1FF
private val SKIN_TONES = 0x1F3FB..0x1F3FF
private val TAGS = 0xE0020..0xE007E
private val PICTURES = listOf(
    0x1F000..0x1F1E5, 0x1F200..0x1F3FA, 0x1F400..0x1FAFF, 0x2600..0x27BF, 0x2300..0x23FF,
    0x2B00..0x2BFF, 0x2194..0x21AA, 0x25AA..0x25FE
)
private val SYMBOLS = setOf(0xA9, 0xAE, 0x203C, 0x2049, 0x2122, 0x2139, 0x24C2, 0x2934, 0x2935, 0x3030, 0x303D, 0x3297, 0x3299)

/** Whether [text] is exactly one emoji: a picture, flag, keycap or joined sequence. */
internal fun isSingleEmoji(text: String): Boolean {
    val points = text.codePoints().toArray()
    if (points.isEmpty()) return false
    if (points.size == 2 && points.all { it in FLAG_LETTERS }) return true
    if (points.last() == KEYCAP) {
        val first = points[0]
        val keycapBase = first == '#'.code || first == '*'.code || first in '0'.code..'9'.code
        return keycapBase && (points.size == 2 || (points.size == 3 && points[1] == EMOJI_STYLE))
    }
    var i = 0
    while (true) {
        val base = points.getOrNull(i) ?: return false
        if (base !in SYMBOLS && PICTURES.none { base in it }) return false
        i++
        if (points.getOrNull(i) == EMOJI_STYLE) i++
        if (points.getOrNull(i)?.let { it in SKIN_TONES } == true) i++
        if (points.getOrNull(i)?.let { it in TAGS } == true) {
            while (points.getOrNull(i)?.let { it in TAGS } == true) i++
            if (points.getOrNull(i) != TAG_END) return false
            i++
        }
        if (i == points.size) return true
        if (points[i] != JOINER) return false
        i++
    }
}

package com.whatsgo.app.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiInputTest {
    @Test fun acceptsOneEmojiOfEveryForm() {
        // heart, face, unicorn, skin tone, family, flag, keycap, subdivision flag, symbol
        for (emoji in listOf("💚", "😂", "🦄", "👍🏽", "👨‍👩‍👧", "🇮🇳", "1️⃣", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", "❤️", "©️")) {
            assertTrue(emoji, isSingleEmoji(emoji))
        }
    }

    @Test fun rejectsTextAndSeveralEmojis() {
        for (text in listOf("", "a", "1", "ok", "💚💚", "💚 ", "a💚", "🇮", "‍", "💚‍")) {
            assertFalse(text, isSingleEmoji(text))
        }
    }
}

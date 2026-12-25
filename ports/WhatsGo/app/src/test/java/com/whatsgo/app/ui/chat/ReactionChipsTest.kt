package com.whatsgo.app.ui.chat

import com.whatsgo.app.ui.chat.models.reactionChips
import com.whatsgo.app.ui.chat.models.ReactionChip
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionChipsTest {
    @Test fun groupsByEmojiAndMarksYours() {
        val raw = listOf("👍\u001F0", "❤️\u001F1", "👍\u001F0", "👍\u001F1").joinToString("\u001E")
        assertEquals(listOf(ReactionChip("👍", 3, true), ReactionChip("❤️", 1, true)), reactionChips(raw))
    }

    @Test fun nothingWhenEmpty() {
        assertEquals(emptyList<ReactionChip>(), reactionChips(null))
        assertEquals(emptyList<ReactionChip>(), reactionChips(""))
    }
}

package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FakeVoiceSecondsTest {
    @Test fun `parses a whole number in range`() {
        assertEquals(90L, parseFakeVoiceSeconds("90"))
        assertEquals(1L, parseFakeVoiceSeconds(" 1 "))
        // no upper limit short of what a whole number can hold
        assertEquals(86_400L, parseFakeVoiceSeconds("86400"))
        assertEquals(2_800_000_555L, parseFakeVoiceSeconds("2800000555"))
        assertEquals(MAX_VOICE_SECONDS, parseFakeVoiceSeconds("4294967295"))
    }

    @Test fun `rejects empty, zero, negative, too large for a number and non numbers`() {
        listOf("", " ", "0", "-5", "12.5", "abc", "4294967296", "99999999999").forEach { assertNull(it, parseFakeVoiceSeconds(it)) }
    }

    @Test fun `uses the real length unless the setting is on with a value`() {
        assertEquals(7L, voiceSecondsToSend(7L, enabled = false, custom = 90L))
        assertEquals(7L, voiceSecondsToSend(7L, enabled = true, custom = null))
        assertEquals(90L, voiceSecondsToSend(7L, enabled = true, custom = 90L))
    }
}

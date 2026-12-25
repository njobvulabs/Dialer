package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSaveNameTest {

    private fun name(sender: String, file: String?) = audioSaveName(sender, file, "Voice note", 0L)

    @Test
    fun namesTheSenderThenTheFile() {
        assertEquals("Asha - My song", name("Asha", "My song.mp3"))
        assertEquals("+91 98765 43210 - take", name("+91 98765 43210", "take.flac"))
    }

    @Test
    fun audioWithoutANameIsNamedByKindAndTime() {
        assertTrue(name("Asha", null).matches(Regex("""Asha - Voice note \d{4}-\d\d-\d\d \d\d\.\d\d\.\d\d""")))
        assertTrue(name("", null).startsWith("Voice note "))
    }

    @Test
    fun neitherPartCanChooseAFolder() {
        val chosen = name("../Asha", "../../etc/passwd")
        assertEquals("Asha - passwd", chosen)
        assertFalse('/' in name("a/b", "c.mp3"))
    }

    @Test
    fun longNamesStillFitAFileName() {
        val long = name("\u0D05".repeat(100), "\uD83C\uDFB5\u0D05".repeat(100) + ".mp3")
        assertTrue(long.toByteArray().size <= 205)
        assertTrue(" - " in long)
    }
}

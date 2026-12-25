package com.whatsgo.app.core.crash

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CrashLogTest {
    @Test fun addressesNumbersAndIdsAreRemoved() {
        val text = CrashLog.redact("send to 919876543210@s.whatsapp.net, 12036302@g.us, +919876543210, id 3EB0A1B2C3D4E5F6A7")
        for (secret in listOf("98765", "12036302", "3EB0A1")) assertFalse(text, secret in text)
        assertEquals("at ChatSession.kt:1234", CrashLog.redact("at ChatSession.kt:1234"))
    }

    @Test fun theOldestTextIsDroppedWhenFull() {
        val file = File.createTempFile("crash", ".txt").apply { deleteOnExit() }
        CrashLog.append(file, "abcdef", limit = 8)
        CrashLog.append(file, "ghij", limit = 8)
        assertEquals("cdefghij", file.readText())
    }
}

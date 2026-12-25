package com.whatsgo.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class UpdaterChecksumTest {
    @Test fun checksumMustMatchExactApkName() {
        val hash = "a".repeat(64)
        assertEquals(hash, Updater.checksumFor("$hash  WhatsGo-nightly.apk", "WhatsGo-nightly.apk"))
        assertThrows(IOException::class.java) {
            Updater.checksumFor("$hash  other.apk", "WhatsGo-nightly.apk")
        }
    }
}

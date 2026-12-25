package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OggOpusWriterTest {
    @Test fun oggCrcUsesNonReflectedPolynomialAndZeroSeed() {
        assertEquals(0x89a1897f.toInt(), OggOpusWriter.crc32("123456789".toByteArray()))
        assertEquals(0, OggOpusWriter.crc32(byteArrayOf()))
    }
}

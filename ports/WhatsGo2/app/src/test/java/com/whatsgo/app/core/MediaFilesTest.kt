package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MediaFilesTest {
    @Test fun unsafeIdsBecomeStableHashNames() {
        assertEquals("safe_123-abc", safeFileName("safe_123-abc"))
        assertEquals("72e4d01dd8ef43d874f587e727c565e2f8838716", safeFileName("../x"))
        assertFalse(safeFileName("a/b").contains('/'))
    }

    @Test fun documentExtensionCannotAddPathSegments() {
        assertEquals("pdf", safeMediaExtension("report.pdf", "bin"))
        assertEquals("bin", safeMediaExtension("report.pdf/../../x", "bin"))
    }
}

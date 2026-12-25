package com.whatsgo.app.ui.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusNavigationTest {
    @Test fun tapsMoveWithinAnUploadersStatuses() {
        assertEquals(1, statusPageAfterTap(0, 3, 1))
        assertEquals(1, statusPageAfterTap(2, 3, -1))
    }

    @Test fun tapsAtTheEdgeMoveToAnotherUploader() {
        assertNull(statusPageAfterTap(0, 3, -1))
        assertNull(statusPageAfterTap(2, 3, 1))
    }

    @Test fun previousUploaderOpensAtTheirLastStatus() {
        assertEquals(2, statusOwnerStartIndex(-1, 3))
        assertEquals(0, statusOwnerStartIndex(1, 3))
    }
}

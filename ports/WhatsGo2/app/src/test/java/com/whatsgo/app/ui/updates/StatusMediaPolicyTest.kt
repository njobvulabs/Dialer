package com.whatsgo.app.ui.updates

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusMediaPolicyTest {
    @Test fun importedVoiceIsLimitedToThirtySeconds() {
        assertEquals(30, statusVoiceDuration(120))
        assertEquals(12, statusVoiceDuration(12))
    }
}

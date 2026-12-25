package com.whatsgo.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterVersionTest {
    @Test fun comparesNumericSegmentsInsteadOfText() {
        assertTrue(Updater.compareVersions("1.10.0", "1.9.9") > 0)
        assertEquals(0, Updater.compareVersions("v1.2", "1.2.0"))
    }

    @Test fun stableReleaseFollowsPrerelease() {
        assertTrue(Updater.compareVersions("1.2.0", "1.2.0-beta.2") > 0)
        assertTrue(Updater.compareVersions("1.2.0-beta.10", "1.2.0-beta.2") > 0)
        assertTrue(Updater.compareVersions("1.2.0-alpha", "1.2.0-beta") < 0)
    }
}

package com.whatsgo.app.ui.updates

import com.whatsgo.app.data.media.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Test

class FitTrimTest {
    @Test fun keepsTheWindowInsideTheVideo() {
        assertEquals(MediaClip(40_000, 20_000), fitTrim(50_000, 70_000, 60_000, 60_000))
        assertEquals(MediaClip(0, 10_000), fitTrim(-5_000, 5_000, 30_000, 60_000))
    }

    @Test fun limitsTheLength() {
        assertEquals(MediaClip(0, 60_000), fitTrim(0, 90_000, 120_000, 60_000))
        assertEquals(MediaClip(10_000, 1_000), fitTrim(10_000, 10_200, 120_000, 60_000))
    }

    @Test fun aShortVideoIsKeptWhole() {
        assertEquals(MediaClip(0, 800), fitTrim(0, 5_000, 800, 60_000))
    }
}

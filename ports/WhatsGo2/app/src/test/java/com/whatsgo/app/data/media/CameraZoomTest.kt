package com.whatsgo.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraZoomTest {

    private fun shown(presets: List<ZoomPreset>) = presets.map { "${it.cameraId}:${zoomText(it.factor)}" }

    @Test
    fun joinedCameraOffersItsWidestZoom() {
        assertEquals(listOf("0:0.6", "0:1", "0:2", "0:5"), shown(zoomPresets("0", 0.6f, 10f, emptyList())))
    }

    @Test
    fun separateWideAndLongLensesAreOffered() {
        val presets = zoomPresets("0", 1f, 8f, listOf(ExtraLens("3", 4.8f), ExtraLens("2", 0.5f)))
        assertEquals(listOf("2:0.5", "0:1", "0:2", "3:4.8"), shown(presets))
    }

    @Test
    fun copiesOfTheMainLensAndTheJoinedWideLensAreLeftOut() {
        val presets = zoomPresets("0", 0.6f, 1f, listOf(ExtraLens("2", 0.6f), ExtraLens("3", 1.02f)))
        assertEquals(listOf("0:0.6", "0:1"), shown(presets))
    }

    @Test
    fun zoomIsShownRelativeToTheMainLens() {
        val presets = zoomPresets("0", 1f, 8f, listOf(ExtraLens("2", 0.5f)))
        assertEquals(1f, lensFactor(presets, "0"), 0.001f)
        assertEquals(0.5f, lensFactor(presets, "2"), 0.001f)
    }

    @Test
    fun swipingZoomsEvenlyAndStopsAtTheEnds() {
        assertEquals(2f, swipedZoom(1f, 1f, 1f, 10f), 0.001f)
        assertEquals(8f, swipedZoom(4f, 1f, 1f, 10f), 0.001f)
        assertEquals(10f, swipedZoom(8f, 1f, 1f, 10f), 0.001f)
        assertEquals(1f, swipedZoom(1.5f, -2f, 1f, 10f), 0.001f)
    }
}

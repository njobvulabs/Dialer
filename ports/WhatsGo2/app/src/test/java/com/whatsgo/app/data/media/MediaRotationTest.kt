package com.whatsgo.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaRotationTest {

    @Test
    fun aQuarterTurnMovesTheTopLeftToTheTopRight() {
        assertEquals(MediaPoint(1f, 0f), MediaPoint(0f, 0f).rotatedClockwise())
        assertEquals(MediaPoint(0.75f, 0.5f), MediaPoint(0.5f, 0.25f).rotatedClockwise())
    }

    @Test
    fun theSamePartStaysCropped() {
        val topLeft = CropFrame(0f, 0f, 0.5f, 0.25f)
        assertEquals(CropFrame(0.75f, 0f, 1f, 0.5f), topLeft.rotatedClockwise())
        assertEquals(CropFrame(), CropFrame().rotatedClockwise())
    }

    @Test
    fun fourTurnsComeBackToTheStart() {
        val stroke: MediaMark = MediaMark.Stroke(listOf(MediaPoint(0.25f, 0.5f)), 0, 0.01f)
        var turned = stroke
        repeat(4) { turned = turned.rotatedClockwise() }
        assertEquals(stroke, turned)
    }
}

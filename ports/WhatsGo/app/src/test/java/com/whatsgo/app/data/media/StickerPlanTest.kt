package com.whatsgo.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerPlanTest {
    @Test
    fun clipStaysInsideTheFileAndTheStickerLimit() {
        assertEquals(MediaClip(0, 5_000), fitClip(0, 60_000, 90_000))
        assertEquals(MediaClip(85_000, 5_000), fitClip(88_000, 5_000, 90_000))
        assertEquals(MediaClip(0, 500), fitClip(-300, 20, 90_000))
        assertEquals(MediaClip(0, 3_200), fitClip(1_000, 5_000, 3_200))
        assertEquals(MediaClip(0, 200), fitClip(50, 5_000, 200))
        assertEquals(MediaClip(0, 0), fitClip(10, 10, 0))
    }

    @Test
    fun framesCoverTheClipExactly() {
        val frames = stickerFrames(MediaClip(2_000, 3_333), 12)
        assertEquals(40, frames.size)
        assertEquals(2_000L, frames.first().timeMs)
        assertEquals(3_333L, frames.sumOf { it.durationMs })
        assertTrue(frames.zipWithNext().all { (a, b) -> a.timeMs + a.durationMs == b.timeMs })
        assertEquals(1, stickerFrames(MediaClip(0, 10), 6).size)
    }

    @Test
    fun thinnedFramesKeepTheRunningTime() {
        val frames = stickerFrames(MediaClip(0, 1_000), 10).take(7)
        assertEquals(listOf(0 to 200L, 2 to 200L, 4 to 200L, 6 to 100L), thinFrames(frames, 2))
        assertEquals(frames.map { it.durationMs }, thinFrames(frames, 1).map { it.second })
    }

    @Test
    fun qualitiesOnlyGoDown() {
        assertEquals(listOf(60, 45, 30, 15, 5), stickerQualities(60))
        assertEquals(listOf(10, 7, 5), stickerQualities(10))
    }

    @Test
    fun picturesAreCentredInTheSquare() {
        assertEquals(Box(0f, 128f, 512f, 256f), fitInSquare(200f, 100f, 512f))
        assertEquals(Box(128f, 0f, 256f, 512f), fitInSquare(1_000f, 2_000f, 512f))
    }

    @Test
    fun centeredSquareCutsTheLongSide() {
        assertEquals(CropFrame(left = 0.25f, right = 0.75f), centeredSquare(200, 100))
        assertEquals(CropFrame(top = 0.25f, bottom = 0.75f), centeredSquare(100, 200))
        assertEquals(CropFrame(), centeredSquare(64, 64))
    }

    @Test
    fun audioBuffersAreCutAtTheClipEdges() {
        // a 100 ms buffer of 1000 frames at 10 kHz, starting at one second
        fun range(startUs: Long, endUs: Long) = clipRange(1_000_000, 1_000, 10_000, startUs, endUs)
        assertEquals(0 until 1_000, range(0, Long.MAX_VALUE))
        assertEquals(500 until 1_000, range(1_050_000, Long.MAX_VALUE))
        assertEquals(0 until 250, range(0, 1_025_000))
        assertTrue(range(2_000_000, 3_000_000).isEmpty())
        assertTrue(range(0, 500_000).isEmpty())
    }
}

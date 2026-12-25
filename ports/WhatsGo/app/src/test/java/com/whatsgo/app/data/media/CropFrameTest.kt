package com.whatsgo.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropFrameTest {
    @Test fun cornerResizesEachAxisIndependently() {
        val frame = CropFrame().resize(1, 1, -0.63f, -0.19f)

        assertEquals(0.37f, frame.width, 0.0001f)
        assertEquals(0.81f, frame.height, 0.0001f)
        assertEquals(0f, frame.left)
        assertEquals(0f, frame.top)
    }

    @Test fun edgeCannotCrossItsOpposite() {
        val frame = CropFrame().resize(-1, -1, 3f, 3f)

        assertTrue(frame.width > 0f)
        assertTrue(frame.height > 0f)
        assertEquals(1f, frame.right)
        assertEquals(1f, frame.bottom)
    }

    @Test fun movingCropPreservesItsSizeAtSourceBoundary() {
        val initial = CropFrame(0.2f, 0.2f, 0.8f, 0.5f)
        val moved = initial.move(-1f, 1f)

        assertEquals(0f, moved.left)
        assertEquals(1f, moved.bottom)
        assertEquals(initial.width, moved.width, 0.0001f)
        assertEquals(initial.height, moved.height, 0.0001f)
    }

    @Test fun pinchKeepsItsAnchorAndPreservesCropProportions() {
        val frame = CropFrame(0.1f, 0.2f, 0.9f, 0.8f)
        val shrunk = frame.zoom(0.5f, MediaPoint(0.3f, 0.4f))

        assertEquals(0.2f, shrunk.left, 0.0001f)
        assertEquals(0.3f, shrunk.top, 0.0001f)
        assertEquals(frame.width / 2, shrunk.width, 0.0001f)
        assertEquals(frame.height / 2, shrunk.height, 0.0001f)
    }

    @Test fun pinchStaysWithinSourceAndKeepsAnExportableCrop() {
        val frame = CropFrame(0.2f, 0.2f, 0.8f, 0.5f)
        val enlarged = frame.zoom(20f, MediaPoint(0.9f, 0.9f))
        val reduced = frame.zoom(0.001f, MediaPoint(0f, 0f))

        assertEquals(1f, enlarged.width, 0.0001f)
        assertTrue(enlarged.top >= 0f && enlarged.bottom <= 1f)
        assertTrue(reduced.width > 0f && reduced.height > 0f)
    }
}

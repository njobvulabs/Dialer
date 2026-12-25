package com.whatsgo.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CropGeometryTest {
    // a landscape picture, 2000×1000, shown in a 500 px frame
    private val wide = CropGeometry(2000, 1000, 500f)

    @Test fun startsWithTheCentreSquare() {
        assertEquals(CropSquare(500, 0, 1000), wide.square(1f, 0f, 0f))
    }

    @Test fun draggingReachesBothEdgesAndNoFurther() {
        val (maxX, maxY) = wide.maxPan(1f)
        assertEquals(250f, maxX, 0.01f)
        assertEquals(0f, maxY, 0.01f)
        // dragging the picture right shows its left side
        assertEquals(0, wide.square(1f, maxX, 0f).left)
        assertEquals(1000, wide.square(1f, -maxX, 0f).left)
        assertEquals(0, wide.square(1f, 10_000f, 0f).left)
    }

    @Test fun zoomingTakesASmallerSquare() {
        assertEquals(CropSquare(750, 250, 500), wide.square(2f, 0f, 0f))
    }

    @Test fun squareStaysInsideAPortraitPicture() {
        val tall = CropGeometry(900, 1600, 720f)
        val bottom = tall.square(1f, 0f, -10_000f)
        assertEquals(CropSquare(0, 700, 900), bottom)
    }
}

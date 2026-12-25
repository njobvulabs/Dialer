package com.whatsgo.app.ui.chat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EditorZoomTest {

    private val view = Size(1000f, 2000f)
    private val picture = Size(1000f, 1000f)

    private fun ViewZoom.pinch(factor: Float, focus: Offset = Offset.Zero, pan: Offset = Offset.Zero) =
        pinched(factor, focus, pan, picture, view)

    @Test
    fun whatIsUnderTheFingersStaysThere() {
        val zoomed = ViewZoom().pinch(2f, focus = Offset(100f, 0f))
        // the point 100 right of the middle is now 200 right of it, moved back by 100
        assertEquals(2f, zoomed.scale, 0.001f)
        assertEquals(-100f, zoomed.offset.x, 0.001f)
    }

    @Test
    fun thePictureCannotBeDraggedPastItsEdge() {
        val zoomed = ViewZoom().pinch(2f).pinch(1f, pan = Offset(5000f, 5000f))
        // 2000 wide in a view of 1000 leaves 500 either side; 2000 tall just fills the height
        assertEquals(Offset(500f, 0f), zoomed.offset)
    }

    @Test
    fun zoomStaysBetweenTheWholePictureAndTheLimit() {
        assertEquals(EDITOR_MAX_ZOOM, ViewZoom().pinch(50f).scale, 0.001f)
        val back = ViewZoom().pinch(3f, focus = Offset(300f, 200f)).pinch(0.01f)
        assertFalse(back.zoomed)
        assertEquals(0f, back.offset.getDistance(), 0.001f)
    }
}

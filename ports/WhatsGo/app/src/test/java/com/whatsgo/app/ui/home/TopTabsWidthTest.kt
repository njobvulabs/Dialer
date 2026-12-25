package com.whatsgo.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class TopTabsWidthTest {

    @Test
    fun spareWidthIsSharedSoThatTheRowIsFilled() {
        assertEquals(listOf(70, 80, 90), filledWidths(listOf(50, 60, 70), 240))
        assertEquals(241, filledWidths(listOf(50, 60, 70), 241).sum())
    }

    @Test
    fun tabsThatDoNotFitKeepTheirWidthAndScroll() {
        assertEquals(listOf(50, 60), filledWidths(listOf(50, 60), 100))
    }
}

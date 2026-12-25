package com.whatsgo.app.ui

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatterTest {
    private fun at(day: Int, hour: Int): Long = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.MARCH, day, hour, 30)
    }.timeInMillis

    @Test fun sameDayIsZero() = assertEquals(0L, TimeFormatter.daysBetween(at(10, 0), at(10, 23)))
    @Test fun lateYesterdayIsOne() = assertEquals(1L, TimeFormatter.daysBetween(at(9, 23), at(10, 0)))
    @Test fun weekAgo() = assertEquals(7L, TimeFormatter.daysBetween(at(3, 12), at(10, 12)))
    @Test fun futureIsNegative() = assertEquals(-1L, TimeFormatter.daysBetween(at(11, 1), at(10, 23)))
}

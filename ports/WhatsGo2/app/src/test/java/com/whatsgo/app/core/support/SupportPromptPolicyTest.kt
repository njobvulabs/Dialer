package com.whatsgo.app.core.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportPromptPolicyTest {
    private val install = 1000L

    /** Opens the app on each of the given days, like a user would. */
    private fun used(vararg days: Long, version: Long = 1, from: SupportPromptState = SupportPromptState()) =
        days.fold(from) { s, d -> SupportPromptPolicy.recordLaunch(s, d, version) }

    @Test fun neverOnInstallDay() {
        val s = used(1000)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1000, install))
    }

    @Test fun notBeforeAWeekEvenIfUsedDaily() {
        val s = used(1000, 1001, 1002, 1003, 1004, 1005)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1005, install))
    }

    @Test fun notWhenAppWasOpenedOnFewDays() {
        val s = used(1000, 1009)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1009, install))
    }

    @Test fun showsAfterAWeekOfRegularUse() {
        val s = used(1000, 1002, 1005, 1007)
        assertTrue(SupportPromptPolicy.shouldShow(s, 1007, install))
    }

    @Test fun openingTwiceInADayCountsOnce() {
        assertEquals(1, used(1000, 1000, 1000).activeDays)
    }

    @Test fun updateAsksSoonerButNotOnInstallDay() {
        val before = used(1000, 1001, version = 1)
        val s = used(1003, version = 2, from = before)
        assertTrue(s.updatePending)
        assertTrue(SupportPromptPolicy.shouldShow(s, 1003, install))
        assertFalse(SupportPromptPolicy.shouldShow(used(1000, version = 1).copy(), 1000, install))
        val fresh = used(1000, version = 2, from = used(1000, version = 1))
        assertFalse(SupportPromptPolicy.shouldShow(fresh, 1000, install))
    }

    @Test fun firstLaunchIsNotAnUpdate() {
        assertFalse(used(1000, version = 5).updatePending)
    }

    @Test fun shownOncePerTwoWeeksEvenIfIgnored() {
        val s = SupportPromptPolicy.onShown(used(1000, 1002, 1005, 1007), 1007)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1020, install))
        assertTrue(SupportPromptPolicy.shouldShow(s, 1021, install))
    }

    @Test fun dismissingBacksOffAndStopsAfterThree() {
        var s = used(1000, 1002, 1005, 1007)
        s = SupportPromptPolicy.onDismissed(s, 1007)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1036, install))
        assertTrue(SupportPromptPolicy.shouldShow(s, 1037, install))
        s = SupportPromptPolicy.onDismissed(s, 1037)
        assertEquals(1097, s.nextEligibleDay)
        s = SupportPromptPolicy.onDismissed(s, 1097)
        assertEquals(1217, s.nextEligibleDay)
        s = SupportPromptPolicy.onDismissed(s, 1217)
        assertFalse(SupportPromptPolicy.shouldShow(s, 5000, install))
    }

    @Test fun updateDoesNotOverrideTheWait() {
        var s = SupportPromptPolicy.onDismissed(used(1000, 1002, 1005, 1007), 1007)
        s = used(1010, version = 2, from = s)
        assertTrue(s.updatePending)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1010, install))
    }

    @Test fun openingTheSupportScreenMeansHalfAYearOfQuiet() {
        val s = SupportPromptPolicy.onSupportOpened(used(1000, 1002, 1005, 1007), 1007)
        assertFalse(SupportPromptPolicy.shouldShow(s, 1186, install))
        assertTrue(SupportPromptPolicy.shouldShow(s, 1187, install))
    }
}

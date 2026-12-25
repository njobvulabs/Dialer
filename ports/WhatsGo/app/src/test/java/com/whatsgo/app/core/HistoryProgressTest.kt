package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryProgressTest {
    private fun after(vararg reported: Long): Int? = reported.fold(null, ::advanceHistoryProgress)

    @Test fun followsTheSync() = assertEquals(46, after(0, 46))

    @Test fun aLateChunkDoesNotUndoTheFinish() = assertEquals(100, after(0, 46, 100, 93))

    @Test fun aChunkWithoutProgressChangesNothing() = assertEquals(100, after(100, 0))

    @Test fun ignoresValuesOutOfRange() {
        assertNull(after(-1))
        assertEquals(46, after(46, 101))
    }
}

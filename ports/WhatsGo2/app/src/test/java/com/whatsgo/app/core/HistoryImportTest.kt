package com.whatsgo.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryImportTest {
    private fun ready(percent: Int?, chats: Int, waited: Long) =
        historyReadyToOpen(HistoryImport(percent, chats), waited)

    @Test fun waitsAtTheStart() = assertFalse(ready(null, 0, 0))

    @Test fun waitsWhileLittleIsSaved() = assertFalse(ready(0, 149, 20_000))

    @Test fun opensOnceEnoughIsSaved() = assertTrue(ready(46, 149, 8_000))

    @Test fun doesNotWaitLongForAPhoneThatSendsNothing() {
        assertFalse(ready(null, 0, HISTORY_EMPTY_WAIT_MS - 1))
        assertTrue(ready(null, 0, HISTORY_EMPTY_WAIT_MS))
    }

    @Test fun neverWaitsPastTheLimit() {
        assertFalse(ready(0, 5, HISTORY_MAX_WAIT_MS - 1))
        assertTrue(ready(0, 5, HISTORY_MAX_WAIT_MS))
    }
}

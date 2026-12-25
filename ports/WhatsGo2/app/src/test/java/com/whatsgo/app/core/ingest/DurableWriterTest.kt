package com.whatsgo.app.core.ingest

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DurableWriterTest {
    private class Full : RuntimeException()

    private val blocked = mutableListOf<Boolean>()
    private val writer = DurableWriter({ it is Full }, { blocked.add(it) }, {}, pause = {})

    @Test fun oneBadItemDoesNotHoldUpTheRest() = runBlocking {
        val stored = mutableListOf<Int>()
        val rejected = mutableListOf<Int>()
        writer.writeAll(
            listOf(1, 2, 3),
            write = { part -> require(2 !in part); stored.addAll(part) },
            reject = { item, _ -> rejected.add(item) }
        )
        assertEquals(listOf(1, 3), stored)
        assertEquals(listOf(2), rejected)
    }

    @Test fun fullStorageKeepsTheDataUntilItFits() = runBlocking {
        var calls = 0
        val stored = mutableListOf<Int>()
        writer.writeAll(
            listOf(1, 2),
            write = { part -> if (++calls <= 10) throw Full(); stored.addAll(part) },
            reject = { _, _ -> error("nothing may be rejected") }
        )
        assertEquals(listOf(1, 2), stored)
        assertEquals(true, blocked.first())
        assertEquals(false, blocked.last())
    }

    @Test fun aRefusedWriteIsGivenUpAfterThreeAttempts() = runBlocking {
        var calls = 0
        assertNotNull(writer.attempt { calls++; error("refused") })
        assertEquals(3, calls)
        assertNull(writer.attempt { })
    }
}

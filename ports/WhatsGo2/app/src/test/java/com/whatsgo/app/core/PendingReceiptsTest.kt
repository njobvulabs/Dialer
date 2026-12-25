package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingReceiptsTest {
    private class Memory : PendingReceiptsStore {
        var lines: Set<String> = emptySet()
        override fun load() = lines
        override fun save(lines: Set<String>) { this.lines = lines }
    }

    @Test fun addedEntriesAreCountedPerScope() {
        val r = PendingReceipts(Memory())
        r.add("chat1", listOf(PendingReceipts.Entry("a", "bob"), PendingReceipts.Entry("b", "bob")))
        r.add("status:bob", listOf(PendingReceipts.Entry("s1", "bob")))
        assertEquals(mapOf("chat1" to 2, "status:bob" to 1), r.counts.value)
    }

    @Test fun anIdIsNotListedTwice() {
        val r = PendingReceipts(Memory())
        r.add("chat1", listOf(PendingReceipts.Entry("a", "bob")))
        r.add("chat1", listOf(PendingReceipts.Entry("a", "bob")))
        assertEquals(1, r.entries("chat1").size)
    }

    @Test fun removingTheLastOneClearsTheScope() {
        val r = PendingReceipts(Memory())
        r.add("chat1", listOf(PendingReceipts.Entry("a", "bob"), PendingReceipts.Entry("b", "bob")))
        r.remove("chat1", setOf("a"))
        assertEquals(listOf(PendingReceipts.Entry("b", "bob")), r.entries("chat1"))
        r.remove("chat1", setOf("b"))
        assertTrue(r.counts.value.isEmpty())
    }

    @Test fun theListSurvivesARestart() {
        val store = Memory()
        PendingReceipts(store).add("chat1", listOf(PendingReceipts.Entry("a", "bob")))
        val again = PendingReceipts(store)
        assertEquals(listOf(PendingReceipts.Entry("a", "bob")), again.entries("chat1"))
        assertEquals(mapOf("chat1" to 1), again.counts.value)
    }

    @Test fun onlyTheNewestAreKept() {
        val r = PendingReceipts(Memory())
        r.add("chat1", (1..PendingReceipts.MAX_PER_SCOPE + 5).map { PendingReceipts.Entry("m$it", "bob") })
        assertEquals(PendingReceipts.MAX_PER_SCOPE, r.entries("chat1").size)
        assertEquals("m6", r.entries("chat1").first().id)
    }
}

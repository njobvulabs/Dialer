package com.whatsgo.app.ui.chat

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptSendGateTest {
    @Test fun aSecondTapWhileSendingDoesNotSendAgain() = runBlocking {
        val gate = ReceiptSendGate()
        val result = CompletableDeferred<Boolean>()
        var sends = 0
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.run("a") { sends++; result.await() } }
        assertEquals(setOf("a"), gate.sending.value)
        assertTrue(gate.run("a") { sends++; false })
        result.complete(true)
        assertTrue(first.await())
        assertEquals(1, sends)
        assertTrue(gate.sending.value.isEmpty())
    }

    @Test fun aFailureIsReportedAndCanBeRetried() = runBlocking {
        val gate = ReceiptSendGate()
        assertFalse(gate.run("g@g.us") { false })
        assertTrue(gate.sending.value.isEmpty())
        assertTrue(gate.run("g@g.us") { true })
    }
}

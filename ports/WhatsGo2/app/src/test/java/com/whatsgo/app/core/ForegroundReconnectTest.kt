package com.whatsgo.app.core

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundReconnectTest {
    private val dropped = EngineConnectionState("disconnected", "socket_closed")

    @Test fun retriesAtOnceThenBacksOffToACap() = runBlocking {
        val waits = mutableListOf<Long>()
        var attempts = 0
        val job = launch {
            keepConnected(MutableStateFlow(dropped), { true }, { attempts++ }) { pause ->
                waits += pause
                if (waits.size == 6) awaitCancellation()
            }
        }
        repeat(20) { yield() }
        job.cancel()

        assertEquals(6, attempts)
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 10_000L, 10_000L), waits)
    }

    @Test fun stopsOnceConnectedAndStartsOverAfterTheNextDrop() = runBlocking {
        val state = MutableStateFlow(dropped)
        val waits = mutableListOf<Long>()
        var attempts = 0
        val job = launch {
            keepConnected(state, { true }, { attempts++ }) { pause ->
                waits += pause
                awaitCancellation()
            }
        }
        repeat(20) { yield() }
        state.value = EngineConnectionState("connected")
        repeat(20) { yield() }
        assertEquals(1, attempts)

        state.value = dropped
        repeat(20) { yield() }
        job.cancel()

        assertEquals(2, attempts)
        assertEquals(listOf(1_000L, 1_000L), waits)
    }

    @Test fun connectsWhenTheSocketWasNeverOpened() = runBlocking {
        var attempts = 0
        val job = launch {
            keepConnected(MutableStateFlow(EngineConnectionState("disconnected")), { true }, { attempts++ }) {
                awaitCancellation()
            }
        }
        repeat(20) { yield() }
        job.cancel()

        assertEquals(1, attempts)
    }

    @Test fun leavesDeliberateDisconnectsAlone() = runBlocking {
        val state = MutableStateFlow(EngineConnectionState("banned", "101"))
        var attempts = 0
        val job = launch { keepConnected(state, { true }, { attempts++ }) { awaitCancellation() } }
        listOf(
            EngineConnectionState("disconnected", "stream_replaced"),
            EngineConnectionState("client_outdated"),
            EngineConnectionState("connection_failed", "401"),
            EngineConnectionState("logged_out", "401")
        ).forEach {
            repeat(20) { yield() }
            state.value = it
        }
        repeat(20) { yield() }
        job.cancel()

        assertEquals(0, attempts)
    }

    @Test fun doesNothingWhenLoggedOut() = runBlocking {
        var attempts = 0
        val job = launch { keepConnected(MutableStateFlow(dropped), { false }, { attempts++ }) }
        repeat(20) { yield() }
        job.cancel()

        assertEquals(0, attempts)
    }
}

package com.whatsgo.app.core

import com.whatsgo.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectionProblemTest {
    @Test fun refusalsAreExplained() {
        assertEquals(R.string.connection_banned, EngineConnectionState("banned", "101").problemMessage())
        assertEquals(R.string.connection_outdated, EngineConnectionState("client_outdated").problemMessage())
        assertEquals(R.string.connection_replaced, EngineConnectionState("disconnected", "stream_replaced").problemMessage())
        assertEquals(R.string.connection_refused, EngineConnectionState("connection_failed", "400").problemMessage())
    }

    @Test fun ordinaryDropsStayQuiet() {
        assertNull(EngineConnectionState("connected").problemMessage())
        assertNull(EngineConnectionState("disconnected", "socket_closed").problemMessage())
        assertNull(EngineConnectionState("degraded", "keepalive_timeout").problemMessage())
    }
}

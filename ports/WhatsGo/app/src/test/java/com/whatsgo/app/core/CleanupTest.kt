package com.whatsgo.app.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CleanupTest {
    @Test fun aFailedStepDoesNotStopTheRest() = runBlocking {
        val ran = mutableListOf<String>()
        val failed = runAll(
            "one" to { ran.add("one") },
            "two" to { error("disk") },
            "three" to { ran.add("three") },
            onFailure = { _, _ -> }
        )
        assertEquals(listOf("one", "three"), ran)
        assertEquals(listOf("two"), failed)
    }
}

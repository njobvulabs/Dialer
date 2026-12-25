package com.whatsgo2.app.core.ingest

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val ITEM_ATTEMPTS = 3
private const val FIRST_WAIT_MS = 1_000L
private const val LONGEST_WAIT_MS = 30_000L

/**
 * Runs incoming-data writes so that one bad item cannot hold up the rest. While storage itself is
 * failing it keeps the data and waits; any other failure is given up after a few attempts.
 */
internal class DurableWriter(
    private val isStorageFailure: (Throwable) -> Boolean,
    private val onBlocked: (Boolean) -> Unit,
    private val onFailure: (Throwable) -> Unit,
    private val pause: suspend (Long) -> Unit = { delay(it) }
) {
    /** Null once written, or the error that made it give up. */
    suspend fun attempt(write: suspend () -> Unit): Throwable? {
        var failures = 0
        var wait = FIRST_WAIT_MS
        while (true) {
            try {
                write()
                onBlocked(false)
                return null
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                onFailure(t)
                if (isStorageFailure(t)) {
                    onBlocked(true)
                } else if (++failures >= ITEM_ATTEMPTS) {
                    return t
                }
                pause(wait)
                wait = (wait * 2).coerceAtMost(LONGEST_WAIT_MS)
            }
        }
    }

    /** Writes the items together; if that is refused, one by one, so only the bad ones are rejected. */
    suspend fun <T> writeAll(
        items: List<T>,
        write: suspend (List<T>) -> Unit,
        reject: suspend (T, Throwable) -> Unit
    ) {
        if (items.isEmpty()) return
        val error = attempt { write(items) } ?: return
        if (items.size == 1) return reject(items.single(), error)
        for (item in items) attempt { write(listOf(item)) }?.let { reject(item, it) }
    }
}

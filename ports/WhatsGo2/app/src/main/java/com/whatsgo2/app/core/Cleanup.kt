package com.whatsgo2.app.core

/** Runs every step even when earlier ones fail, and returns the names of those that failed. */
internal suspend fun runAll(
    vararg steps: Pair<String, suspend () -> Unit>,
    onFailure: (String, Throwable) -> Unit
): List<String> = steps.mapNotNull { (name, step) ->
    try {
        step()
        null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        onFailure(name, e)
        name
    }
}

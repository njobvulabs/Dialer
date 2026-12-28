package com.whatsgo2.app.core

import android.content.Context
import java.io.File

private val ENGINE_FILES = listOf("whatsgo2.db", "whatsgo2.db-shm", "whatsgo2.db-wal")
private val DATA_DIRS = listOf("whatsgo2.db-history", "media", "stickers", "status_media", "avatars", "avatars_full", "wallpapers")

private fun pendingMarker(context: Context) = File(context.filesDir, "wipe_pending")

internal fun deleteEngineFiles(context: Context) = ENGINE_FILES.forEach { name ->
    val file = File(context.filesDir, name)
    if (file.exists() && !file.delete()) error("Could not delete $name")
}

internal fun deleteDataDirs(context: Context) = DATA_DIRS.forEach { name ->
    val dir = File(context.filesDir, name)
    if (dir.exists() && !dir.deleteRecursively()) error("Could not delete $name")
}

/** Remembers that a logout left files behind. */
internal fun markWipePending(context: Context) {
    pendingMarker(context).createNewFile()
}

/** Deletes what an earlier logout could not, before the engine opens again. */
internal fun finishPendingWipe(context: Context) {
    val marker = pendingMarker(context)
    if (!marker.exists()) return
    val done = listOf(
        runCatching { deleteEngineFiles(context) },
        runCatching { deleteDataDirs(context) },
        runCatching { com.whatsgo2.app.core.db.AppDatabase.get(context).clearAllTables() }
    ).all { it.isSuccess }
    if (done) marker.delete()
}

package com.example.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies a SAF document into app cache so the built-in viewers/players can open it
 * through the normal File-based route. Stale copies are pruned best-effort.
 */
suspend fun copySafDocumentToCache(
    context: Context,
    doc: SafDocument,
    subdir: String = "saf_open"
): File? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, subdir).apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.lastModified() < cutoff) old.delete()
        }
        val rawName = doc.name?.takeIf { it.isNotBlank() } ?: "shared_file"
        val safeName = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
            .trim()
            .takeIf { it.isNotEmpty() && it != "." && it != ".." }
            ?: "shared_file"
        val target = File(dir, safeName)
        if (target.exists()) target.delete()
        doc.openInputStream()?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        target.takeIf { it.length() > 0L }
    }.getOrNull()
}

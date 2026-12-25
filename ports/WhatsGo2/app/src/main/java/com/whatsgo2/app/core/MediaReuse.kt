package com.whatsgo2.app.core

import java.io.File
import java.security.MessageDigest

/**
 * The first of [candidates] that is a file of [length] bytes hashing to [sha256], for finding
 * content already on the phone among files whose hash was never recorded. Reads files whose
 * size matches: call off the main thread.
 */
internal fun fileWithContent(candidates: List<String>, length: Long, sha256: ByteArray): File? {
    if (length <= 0 || sha256.isEmpty()) return null
    return candidates.asSequence().map(::File)
        .filter { it.isFile && it.length() == length }
        .firstOrNull { runCatching { sha256Of(it).contentEquals(sha256) }.getOrDefault(false) }
}

private fun sha256Of(file: File): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest()
}

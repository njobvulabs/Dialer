package com.whatsgo2.app.core

import com.whatsgo2.app.core.db.MessageEntity
import com.whatsgo2.app.core.db.StickerEntity
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Where one upload of a sticker can be downloaded from. */
internal class StickerLink(
    val url: String,
    val directPath: String,
    val mediaKey: ByteArray,
    val fileEncSha256: ByteArray,
    val fileSha256: ByteArray,
    val fileLength: Long
)

internal fun StickerEntity.link() =
    StickerLink(url, directPath, mediaKey, fileEncSha256, fileSha256, fileLength)

internal fun MessageEntity.stickerLink(): StickerLink? {
    val key = mediaKey?.takeIf { it.isNotEmpty() } ?: return null
    val path = mediaDirectPath?.takeIf { it.isNotBlank() } ?: return null
    return StickerLink(
        mediaUrl.orEmpty(), path, key, mediaFileEncSha256 ?: ByteArray(0), mediaFileSha256 ?: ByteArray(0),
        mediaFileLength ?: 0L
    )
}

/** This link no longer gives the file, though another upload of the same picture might. */
private val DEAD_LINK = Regex("status code (403|404|410)|hash of media .*doesn't match")

/** GONE: no link gives the file any more. LATER: it couldn't be tried properly, such as offline. */
internal enum class StickerFetch { FETCHED, GONE, LATER }

/**
 * Gets a sticker's file, from a copy already on this device or from any link to it that still
 * works. WhatsApp deletes files from its server after a while, so some can't be had at all.
 *
 * [download] saves a link to a file and returns null, or says why it couldn't.
 */
internal class StickerFetcher(private val download: (StickerLink, File) -> String?) {
    private val downloads = Semaphore(4)

    /** On [StickerFetch.FETCHED], [target] holds the sticker. */
    suspend fun fetch(target: File, sha256: ByteArray, copies: List<String>, links: List<StickerLink>): StickerFetch {
        for (path in copies.distinct()) {
            val copy = File(path)
            if (copy.isFile && matches(copy, sha256)) {
                copy.copyTo(target, overwrite = true)
                return StickerFetch.FETCHED
            }
        }
        for (link in links.distinctBy { it.directPath }) {
            val error = downloads.withPermit { download(link, target) } ?: return StickerFetch.FETCHED
            // anything else, such as being offline, would fail for every other link too
            if (!DEAD_LINK.containsMatchIn(error)) return StickerFetch.LATER
        }
        return StickerFetch.GONE
    }

    private fun matches(file: File, sha256: ByteArray): Boolean =
        sha256.isNotEmpty() && MessageDigest.getInstance("SHA-256").digest(file.readBytes()).contentEquals(sha256)
}

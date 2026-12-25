package com.whatsgo.app.core

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StickerFetcherTest {
    @get:Rule val folder = TemporaryFolder()

    private val picture = byteArrayOf(1, 2, 3)
    private val sha = MessageDigest.getInstance("SHA-256").digest(picture)
    private val tried = mutableListOf<String>()

    private fun link(path: String) = StickerLink("", path, byteArrayOf(1), byteArrayOf(2), sha, 3)

    /** Only the paths in [working] download; the others fail with [error]. */
    private fun fetch(
        vararg links: String,
        working: String = "",
        error: String = "download failed with status code 410",
        copies: List<String> = emptyList()
    ): StickerFetch {
        val fetcher = StickerFetcher { link, target ->
            tried += link.directPath
            if (link.directPath == working) null.also { target.writeBytes(picture) } else error
        }
        return runBlocking { fetcher.fetch(File(folder.root, "out.webp"), sha, copies, links.map(::link)) }
    }

    @Test
    fun aCopyOnTheDeviceIsReusedOnlyIfItIsTheSamePicture() {
        val wrong = folder.newFile("wrong").apply { writeBytes(byteArrayOf(9)) }
        val right = folder.newFile("right").apply { writeBytes(picture) }
        assertEquals(StickerFetch.FETCHED, fetch("/a", copies = listOf("/missing", wrong.path, right.path)))
        assertEquals(emptyList<String>(), tried)
    }

    @Test
    fun deadLinksGiveWayToOtherLinks() {
        assertEquals(StickerFetch.FETCHED, fetch("/a", "/a", "/b", working = "/b"))
        assertEquals(listOf("/a", "/b"), tried)
    }

    @Test
    fun aFileThatDoesNotMatchItsHashIsADeadLinkToo() {
        val mismatch = "failed to download media from last host: hash of media ciphertext doesn't match"
        assertEquals(StickerFetch.FETCHED, fetch("/a", "/b", working = "/b", error = mismatch))
    }

    @Test
    fun beingOfflineStopsAtTheFirstLink() {
        assertEquals(StickerFetch.LATER, fetch("/a", "/b", error = "dial tcp: no such host"))
        assertEquals(listOf("/a"), tried)
    }

    @Test
    fun nothingLeftToTryFails() {
        assertEquals(StickerFetch.GONE, fetch("/a", "/b"))
        assertEquals(listOf("/a", "/b"), tried)
    }
}

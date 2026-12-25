package com.whatsgo.app.ui.updates

import com.whatsgo.app.core.db.StatusEntity
import com.whatsgo.app.data.keepingLocalState
import com.whatsgo.app.data.visibleStatuses
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusStateTest {
    private fun status(name: String = "", viewed: Boolean = false, path: String? = null, thumbnail: ByteArray = ByteArray(0)) =
        StatusEntity(
            id = "s", senderJid = "a", senderName = name, timestamp = 1, fromMe = false, mediaType = "image",
            text = "", backgroundColor = 0, url = "", directPath = "", mediaKey = ByteArray(0),
            fileEncSHA256 = ByteArray(0), fileSHA256 = ByteArray(0), fileLength = 0, mimetype = "image/jpeg",
            thumbnail = thumbnail, localPath = path, viewed = viewed, expiresAt = 2
        )

    @Test fun aStatusThatArrivesAgainStaysViewedAndDownloaded() {
        val old = status(name = "Asha", viewed = true, path = "/saved", thumbnail = byteArrayOf(1))
        val merged = status().keepingLocalState(old)
        assertTrue(merged.viewed)
        assertEquals("/saved", merged.localPath)
        assertEquals("Asha", merged.senderName)
        assertArrayEquals(byteArrayOf(1), merged.thumbnail)
    }

    @Test fun aNewStatusIsKeptAsItArrived() {
        val new = status()
        assertSame(new, new.keepingLocalState(null))
    }

    @Test fun aRepeatedStatusDoesNotUndoADeletion() {
        val merged = status().keepingLocalState(status().copy(isDeleted = true))
        assertTrue(merged.isDeleted)
    }

    @Test fun deletedStatusesFollowTheKeepDeletedSetting() {
        val active = status()
        val deleted = status().copy(id = "deleted", isDeleted = true)
        assertEquals(listOf(active), visibleStatuses(listOf(active, deleted), false))
        assertEquals(listOf(active, deleted), visibleStatuses(listOf(active, deleted), true))
    }

    @Test fun savedFilesGetAType() {
        assertEquals("audio/ogg", statusMimeType("voice", "audio/ogg; codecs=opus"))
        assertEquals("video/mp4", statusMimeType("video", ""))
        assertEquals("image/jpeg", statusMimeType("image", ""))
    }
}

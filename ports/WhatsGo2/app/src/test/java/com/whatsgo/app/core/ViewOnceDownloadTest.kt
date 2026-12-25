package com.whatsgo.app.core

import com.whatsgo.app.core.db.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Test

class ViewOnceDownloadTest {
    @Test fun directPathTakesPriority() {
        assertEquals("/media?token=abc", viewOnceDownloadPath("/media?token=abc", "https://example.org/file"))
    }

    @Test fun fallsBackToSignedMediaUrlPathAndQuery() {
        assertEquals(
            "/m/encoded%20name?token=a%2Fb",
            viewOnceDownloadPath(null, "https://mmg.whatsapp.net/m/encoded%20name?token=a%2Fb")
        )
        assertEquals("/media?", viewOnceDownloadPath("/media", null))
    }

    @Test fun ignoresUntrustedUrlAndProtocolRelativePath() {
        assertNull(viewOnceDownloadPath("//example.org/file", "https://whatsapp.net.example.org/file"))
        assertNull(viewOnceDownloadPath(null, "http://mmg.whatsapp.net/file"))
        assertNull(viewOnceDownloadPath(null, "https://user@mmg.whatsapp.net/file"))
    }

    @Test fun restoresImageAndVideoTypeWithoutExposingTheRecoveredPayload() {
        for (type in listOf("image", "video")) {
            val replay = MessageEntity(
                messageId = "missing", chatJid = "chat", senderJid = "sender", text = "caption",
                timestamp = 1, fromMe = false, mediaType = type, mediaCaption = "caption",
                mediaThumbnail = byteArrayOf(1), mediaLocalPath = "/previous/path",
                mediaDirectPath = "/media?token=abc", mediaKey = byteArrayOf(2)
            )
            val recovered = replay.protectRecoveredViewOnceMedia(knownViewOnce = true)
            assertEquals("${type}_once", recovered.mediaType)
            assertEquals("", recovered.text)
            assertNull(recovered.mediaCaption)
            assertNull(recovered.mediaThumbnail)
            assertNull(recovered.mediaLocalPath)
            assertSame(replay.mediaKey, recovered.mediaKey)
            assertEquals(replay.mediaDirectPath, recovered.mediaDirectPath)
            assertSame(replay, replay.protectRecoveredViewOnceMedia(knownViewOnce = false))
        }
    }
}

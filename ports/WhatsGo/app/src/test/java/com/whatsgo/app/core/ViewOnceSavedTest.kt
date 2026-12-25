package com.whatsgo.app.core

import com.whatsgo.app.core.db.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ViewOnceSavedTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun closingKeepsASavedFileAndDeletesAOneTimeCopy() {
        val saved = folder.newFile("saved.jpg")
        ViewOnceContent.Media(saved, ViewOnceKind.PHOTO, "image/jpeg", saved = true).discard()
        assertTrue(saved.exists())

        val once = folder.newFile("once.jpg")
        ViewOnceContent.Media(once, ViewOnceKind.PHOTO, "image/jpeg").discard()
        assertFalse(once.exists())
    }

    @Test fun cleanupKeepsReferencedFilesAndDownloadsInProgress() {
        val kept = folder.newFile("kept.jpg")
        val orphan = folder.newFile("orphan.mp4")
        val partial = folder.newFile("new$VIEW_ONCE_PARTIAL_SUFFIX")
        assertEquals(
            listOf(orphan),
            orphanedViewOnceFiles(listOf(kept, orphan, partial), setOf(kept.path))
        )
    }

    @Test fun erasingASentMessageLeavesNothingToOpen() {
        val erased = MessageEntity(
            messageId = "sent", chatJid = "chat", senderJid = "me", text = "", timestamp = 1, fromMe = true,
            mediaType = "text_once", mediaCaption = "secret", mediaLocalPath = "/saved", mediaKey = byteArrayOf(1)
        ).withoutViewOncePayload()
        assertNull(erased.mediaCaption)
        assertNull(erased.mediaLocalPath)
        assertNull(erased.mediaKey)
        assertEquals("text_once", erased.mediaType)
    }

    @Test fun aResentOwnAttachmentStaysViewOnce() {
        val replay = MessageEntity(
            messageId = "sent", chatJid = "chat", senderJid = "me", text = "", timestamp = 1,
            fromMe = true, mediaType = "image"
        )
        assertEquals("image_once", replay.protectRecoveredViewOnceMedia(knownViewOnce = true).mediaType)
    }

    @Test fun picksTypeAndSuffixForSavedAttachments() {
        assertEquals("audio/ogg", viewOnceMimeType(ViewOnceKind.VOICE, "audio/ogg; codecs=opus"))
        assertEquals("video/mp4", viewOnceMimeType(ViewOnceKind.VIDEO, ""))
        assertEquals("image/jpeg", viewOnceMimeType(ViewOnceKind.PHOTO, null))
        assertEquals(".png", viewOnceFileSuffix(ViewOnceKind.PHOTO, "image/png"))
        assertEquals(".jpg", viewOnceFileSuffix(ViewOnceKind.PHOTO, null))
        assertEquals(".ogg", viewOnceFileSuffix(ViewOnceKind.VOICE, "audio/ogg; codecs=opus"))
    }
}

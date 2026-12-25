package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageEditingTest {
    private fun editable(
        chatJid: String = "1@s.whatsapp.net", messageId: String = "id", fromMe: Boolean = true,
        isDeleted: Boolean = false, isForwarded: Boolean = false, status: String = "sent",
        mediaType: String? = null, caption: String? = null, hasEditSource: Boolean = false
    ) = canEditContent(chatJid, messageId, fromMe, isDeleted, isForwarded, status, mediaType, caption, hasEditSource)

    @Test fun ownDeliveredTextCanBeEdited() {
        assertTrue(editable())
        assertTrue(editable(status = "read"))
    }

    @Test fun otherPeoplesUnsentDeletedAndForwardedMessagesCannot() {
        assertFalse(editable(fromMe = false))
        assertFalse(editable(status = "sending"))
        assertFalse(editable(status = "failed"))
        assertFalse(editable(messageId = "local_1"))
        assertFalse(editable(isDeleted = true))
        assertFalse(editable(isForwarded = true))
    }

    @Test fun onlyTheTextOfAChannelPostCanBeEditedAndForLonger() {
        assertTrue(editable(chatJid = "1@newsletter"))
        assertFalse(editable(chatJid = "1@newsletter", fromMe = false))
        assertFalse(editable(chatJid = "1@newsletter", mediaType = "image", caption = "words", hasEditSource = true))
        assertEquals(CHANNEL_POST_WINDOW_SEC, editWindowSec("1@newsletter"))
        assertEquals(EDIT_WINDOW_SEC, editWindowSec("1@s.whatsapp.net"))
    }

    @Test fun onlyPhotoVideoAndDocumentCaptionsCanBeEdited() {
        for (type in listOf("image", "video", "document")) {
            assertTrue(editable(mediaType = type, caption = "words", hasEditSource = true))
            assertFalse(editable(mediaType = type, hasEditSource = true))
            assertFalse(editable(mediaType = type, caption = "words"))
        }
        for (type in listOf("audio", "voice", "sticker", "image_once", "text_once")) {
            assertFalse(editable(mediaType = type, caption = "words", hasEditSource = true))
        }
    }
}

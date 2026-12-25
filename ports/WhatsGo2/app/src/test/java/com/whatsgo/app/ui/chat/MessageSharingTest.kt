package com.whatsgo.app.ui.chat

import com.whatsgo.app.core.MEDIA_VISIBILITY_OFF
import com.whatsgo.app.core.MEDIA_VISIBILITY_ON
import com.whatsgo.app.core.MediaSaver
import com.whatsgo.app.core.isMediaVisible
import com.whatsgo.app.ui.chat.models.ChatMessage
import com.whatsgo.app.ui.chat.models.MediaAttachment
import com.whatsgo.app.ui.chat.models.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSharingTest {
    private fun message(text: String = "", media: MediaAttachment? = null) =
        ChatMessage(id = 1, messageId = "m", senderJid = "s", text = text, isMine = false, media = media)

    private fun photo(downloaded: Boolean = true) =
        MediaAttachment(type = MediaType.IMAGE, urlOrPath = if (downloaded) "/x.jpg" else "", isDownloaded = downloaded)

    @Test fun textAndCaptionsCanBeCopied() {
        assertEquals("hello", message("hello").copyableText)
        assertEquals("caption", message("caption", photo(downloaded = false)).copyableText)
        assertNull(message(media = photo()).copyableText)
    }

    @Test fun hiddenContentStaysInTheChat() {
        val deleted = message("gone").copy(isDeleted = true)
        assertNull(deleted.copyableText)
        assertFalse(deleted.isShareable)
        assertEquals("gone", deleted.copy(showDeletedContent = true).copyableText)
        val notice = message("added").copy(isSystem = true)
        assertNull(notice.copyableText)
        assertFalse(notice.isShareable)
    }

    @Test fun onlyDownloadedMediaIsSharedOrSaved() {
        assertTrue(message(media = photo()).isShareable)
        assertTrue(message(media = photo()).isSavableToGallery)
        assertFalse(message("caption", photo(downloaded = false)).isShareable)
        assertFalse(message("text").isSavableToGallery)
        val document = MediaAttachment(type = MediaType.DOCUMENT, urlOrPath = "/a.pdf", isDownloaded = true)
        assertTrue(message(media = document).isShareable)
        assertFalse(message(media = document).isSavableToGallery)
    }

    @Test fun voiceMessagesAndAudioCanBeSaved() {
        fun media(type: MediaType, mime: String? = null, name: String? = null) = MediaAttachment(
            type = type, urlOrPath = "/a", isDownloaded = true, mimeType = mime, fileName = name
        )
        val voice = media(MediaType.VOICE, "audio/ogg; codecs=opus")
        val song = media(MediaType.AUDIO, "audio/mpeg", "My song.mp3")
        val sentAsDocument = media(MediaType.DOCUMENT, "audio/flac", "take.flac")
        for (audio in listOf(voice, song, sentAsDocument)) assertTrue(message(media = audio).isSavableToGallery)
        assertFalse(message(media = voice.copy(isDownloaded = false)).isSavableToGallery)
        assertEquals("audio/ogg", voice.galleryMimeType())
        assertEquals("audio/ogg", media(MediaType.AUDIO, "application/ogg").galleryMimeType())
        assertTrue(MediaSaver.displayName("a", song.galleryMimeType()).endsWith(".mp3"))
        assertTrue(MediaSaver.displayName("a", voice.galleryMimeType()).endsWith(".ogg"))
        assertTrue(MediaSaver.displayName("a", "audio/mp4").endsWith(".m4a"))
    }

    @Test fun shareTypeCoversEveryFile() {
        assertEquals("text/plain", commonMimeType(emptyList()))
        assertEquals("image/png", commonMimeType(listOf("image/png", "image/png")))
        assertEquals("image/*", commonMimeType(listOf("image/png", "image/jpeg")))
        assertEquals("*/*", commonMimeType(listOf("image/png", "video/mp4")))
    }

    @Test fun sendersCannotChooseThePathOfASharedFile() {
        assertEquals("passwd", safeFileName("../../etc/passwd"))
        assertEquals("a_b.pdf", safeFileName("a\u0000b.pdf"))
        assertNull(safeFileName(".."))
        assertNull(safeFileName(null))
    }

    @Test fun aChatOverridesTheMediaVisibilitySwitch() {
        assertTrue(isMediaVisible(forAll = false, forChat = MEDIA_VISIBILITY_ON))
        assertFalse(isMediaVisible(forAll = true, forChat = MEDIA_VISIBILITY_OFF))
        assertTrue(isMediaVisible(forAll = true, forChat = ""))
        assertFalse(isMediaVisible(forAll = false, forChat = ""))
    }
}

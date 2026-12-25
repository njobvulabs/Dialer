package com.whatsgo.app.core.ingest

import com.whatsgo.app.core.db.MessageEntity
import java.lang.reflect.Modifier
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParkedCodecTest {
    @Test fun everyFieldSurvives() {
        val full = MessageEntity(
            messageId = "messageId",
            chatJid = "chatJid",
            senderJid = "senderJid",
            text = "text",
            timestamp = 5L,
            fromMe = true,
            isRead = true,
            quotedId = "quotedId",
            quotedText = "quotedText",
            quotedSenderJid = "quotedSenderJid",
            mediaType = "mediaType",
            mediaCaption = "mediaCaption",
            mediaMimetype = "mediaMimetype",
            mediaUrl = "mediaUrl",
            mediaDirectPath = "mediaDirectPath",
            mediaKey = byteArrayOf(15, 2),
            mediaFileEncSha256 = byteArrayOf(16, 2),
            mediaFileSha256 = byteArrayOf(17, 2),
            mediaFileLength = 19L,
            mediaThumbnail = byteArrayOf(19, 2),
            mediaLocalPath = "mediaLocalPath",
            mediaFileName = "mediaFileName",
            status = "status",
            mediaSeconds = 24L,
            mediaWaveform = byteArrayOf(24, 2),
            mediaAnimated = true,
            isDeleted = true,
            deletedAt = 28L,
            isForwarded = true,
            isPinned = true,
            pinnedAt = 31L,
            pinExpiresAt = 32L,
            stickerAudio = byteArrayOf(32, 2),
            stickerAudioPath = "stickerAudioPath",
            isEdited = true,
            editSource = byteArrayOf(35, 2),
            mentions = "mentions",
            pollOptions = "pollOptions",
            pollSelectable = 2
        )
        val (copy, pushName) = decodeParked(encodeParked(full, "Name"))
        assertEquals("Name", pushName)
        assertEquals(full.messageId, copy.messageId)
        assertEquals(full.chatJid, copy.chatJid)
        assertEquals(full.senderJid, copy.senderJid)
        assertEquals(full.text, copy.text)
        assertEquals(full.timestamp, copy.timestamp)
        assertEquals(full.fromMe, copy.fromMe)
        assertEquals(full.isRead, copy.isRead)
        assertEquals(full.quotedId, copy.quotedId)
        assertEquals(full.quotedText, copy.quotedText)
        assertEquals(full.quotedSenderJid, copy.quotedSenderJid)
        assertEquals(full.mediaType, copy.mediaType)
        assertEquals(full.mediaCaption, copy.mediaCaption)
        assertEquals(full.mediaMimetype, copy.mediaMimetype)
        assertEquals(full.mediaUrl, copy.mediaUrl)
        assertEquals(full.mediaDirectPath, copy.mediaDirectPath)
        assertArrayEquals(full.mediaKey, copy.mediaKey)
        assertArrayEquals(full.mediaFileEncSha256, copy.mediaFileEncSha256)
        assertArrayEquals(full.mediaFileSha256, copy.mediaFileSha256)
        assertEquals(full.mediaFileLength, copy.mediaFileLength)
        assertArrayEquals(full.mediaThumbnail, copy.mediaThumbnail)
        assertEquals(full.mediaLocalPath, copy.mediaLocalPath)
        assertEquals(full.mediaFileName, copy.mediaFileName)
        assertEquals(full.status, copy.status)
        assertEquals(full.mediaSeconds, copy.mediaSeconds)
        assertArrayEquals(full.mediaWaveform, copy.mediaWaveform)
        assertEquals(full.mediaAnimated, copy.mediaAnimated)
        assertEquals(full.isDeleted, copy.isDeleted)
        assertEquals(full.deletedAt, copy.deletedAt)
        assertEquals(full.isForwarded, copy.isForwarded)
        assertEquals(full.isPinned, copy.isPinned)
        assertEquals(full.pinnedAt, copy.pinnedAt)
        assertEquals(full.pinExpiresAt, copy.pinExpiresAt)
        assertArrayEquals(full.stickerAudio, copy.stickerAudio)
        assertEquals(full.stickerAudioPath, copy.stickerAudioPath)
        assertEquals(full.isEdited, copy.isEdited)
        assertArrayEquals(full.editSource, copy.editSource)
        assertEquals(full.mentions, copy.mentions)
        assertEquals(full.pollOptions, copy.pollOptions)
        assertEquals(full.pollSelectable, copy.pollSelectable)
    }

    @Test fun messagesParkedBeforePollsStillDecode() {
        val bare = MessageEntity("id", "chat", "sender", "text", 1L, false)
        val current = encodeParked(bare, "Name")
        val trailingPollBytes = 4 + 4
        val older = current.copyOf(current.size - trailingPollBytes)
        java.nio.ByteBuffer.wrap(older).putInt(0, 1)
        val (copy, pushName) = decodeParked(older)
        assertEquals("Name", pushName)
        assertEquals(bare, copy)
    }

    @Test fun missingValuesStayMissing() {
        val bare = MessageEntity("id", "chat", "sender", "x".repeat(100_000), 1L, false)
        val (copy, _) = decodeParked(encodeParked(bare, ""))
        assertEquals(bare.text, copy.text)
        assertNull(copy.mediaKey)
        assertNull(copy.mediaSeconds)
    }

    /** A new column must be added to the codec too. */
    @Test fun codecKnowsEveryColumn() {
        val columns = MessageEntity::class.java.declaredFields.count { !Modifier.isStatic(it.modifiers) }
        assertEquals(39, columns)
    }
}

package com.whatsgo2.app.core.ingest

import com.whatsgo2.app.core.db.MessageEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

private const val FORMAT = 2
private const val FIRST_FORMAT = 1

/** A message and its sender's push name as bytes, for the parked_messages table. */
internal fun encodeParked(message: MessageEntity, pushName: String): ByteArray {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { out ->
        out.writeInt(FORMAT)
        out.writeText(pushName)
        out.writeText(message.messageId)
        out.writeText(message.chatJid)
        out.writeText(message.senderJid)
        out.writeText(message.text)
        out.writeLong(message.timestamp)
        out.writeBoolean(message.fromMe)
        out.writeBoolean(message.isRead)
        out.writeText(message.quotedId)
        out.writeText(message.quotedText)
        out.writeText(message.quotedSenderJid)
        out.writeText(message.mediaType)
        out.writeText(message.mediaCaption)
        out.writeText(message.mediaMimetype)
        out.writeText(message.mediaUrl)
        out.writeText(message.mediaDirectPath)
        out.writeBlob(message.mediaKey)
        out.writeBlob(message.mediaFileEncSha256)
        out.writeBlob(message.mediaFileSha256)
        out.writeOptionalLong(message.mediaFileLength)
        out.writeBlob(message.mediaThumbnail)
        out.writeText(message.mediaLocalPath)
        out.writeText(message.mediaFileName)
        out.writeText(message.status)
        out.writeOptionalLong(message.mediaSeconds)
        out.writeBlob(message.mediaWaveform)
        out.writeBoolean(message.mediaAnimated)
        out.writeBoolean(message.isDeleted)
        out.writeLong(message.deletedAt)
        out.writeBoolean(message.isForwarded)
        out.writeBoolean(message.isPinned)
        out.writeLong(message.pinnedAt)
        out.writeLong(message.pinExpiresAt)
        out.writeBlob(message.stickerAudio)
        out.writeText(message.stickerAudioPath)
        out.writeBoolean(message.isEdited)
        out.writeBlob(message.editSource)
        out.writeText(message.mentions)
        out.writeText(message.pollOptions)
        out.writeInt(message.pollSelectable)
    }
    return bytes.toByteArray()
}

internal fun decodeParked(payload: ByteArray): Pair<MessageEntity, String> {
    val input = DataInputStream(ByteArrayInputStream(payload))
    val format = input.readInt()
    require(format in FIRST_FORMAT..FORMAT) { "unknown parked message format $format" }
    val pushName = input.readText()!!
    val message = MessageEntity(
        messageId = input.readText()!!,
        chatJid = input.readText()!!,
        senderJid = input.readText()!!,
        text = input.readText()!!,
        timestamp = input.readLong(),
        fromMe = input.readBoolean(),
        isRead = input.readBoolean(),
        quotedId = input.readText(),
        quotedText = input.readText(),
        quotedSenderJid = input.readText(),
        mediaType = input.readText(),
        mediaCaption = input.readText(),
        mediaMimetype = input.readText(),
        mediaUrl = input.readText(),
        mediaDirectPath = input.readText(),
        mediaKey = input.readBlob(),
        mediaFileEncSha256 = input.readBlob(),
        mediaFileSha256 = input.readBlob(),
        mediaFileLength = input.readOptionalLong(),
        mediaThumbnail = input.readBlob(),
        mediaLocalPath = input.readText(),
        mediaFileName = input.readText(),
        status = input.readText()!!,
        mediaSeconds = input.readOptionalLong(),
        mediaWaveform = input.readBlob(),
        mediaAnimated = input.readBoolean(),
        isDeleted = input.readBoolean(),
        deletedAt = input.readLong(),
        isForwarded = input.readBoolean(),
        isPinned = input.readBoolean(),
        pinnedAt = input.readLong(),
        pinExpiresAt = input.readLong(),
        stickerAudio = input.readBlob(),
        stickerAudioPath = input.readText(),
        isEdited = input.readBoolean(),
        editSource = input.readBlob(),
        mentions = input.readText()
    )
    if (format < 2) return message to pushName
    return message.copy(pollOptions = input.readText(), pollSelectable = input.readInt()) to pushName
}

private fun DataOutputStream.writeBlob(value: ByteArray?) {
    writeInt(value?.size ?: -1)
    if (value != null) write(value)
}

private fun DataOutputStream.writeText(value: String?) = writeBlob(value?.toByteArray(Charsets.UTF_8))

private fun DataOutputStream.writeOptionalLong(value: Long?) {
    writeBoolean(value != null)
    if (value != null) writeLong(value)
}

private fun DataInputStream.readBlob(): ByteArray? {
    val size = readInt()
    return if (size < 0) null else ByteArray(size).also { readFully(it) }
}

private fun DataInputStream.readText(): String? = readBlob()?.toString(Charsets.UTF_8)

private fun DataInputStream.readOptionalLong(): Long? = if (readBoolean()) readLong() else null

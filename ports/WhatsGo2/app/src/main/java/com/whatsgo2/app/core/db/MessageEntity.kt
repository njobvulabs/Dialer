package com.whatsgo2.app.core.db

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["chatJid", "timestamp"]),
        Index(value = ["chatJid", "fromMe", "isRead"]),
        Index(value = ["chatJid", "isPinned"]),
        Index(value = ["quotedId"])
    ]
)

data class MessageEntity(
    @PrimaryKey val messageId: String,
    val chatJid: String,
    val senderJid: String,
    val text: String,
    val timestamp: Long,
    val fromMe: Boolean,
    val isRead: Boolean = false,
    val quotedId: String? = null,
    val quotedText: String? = null,
    val quotedSenderJid: String? = null,
    val mediaType: String? = null,
    val mediaCaption: String? = null,
    val mediaMimetype: String? = null,
    val mediaUrl: String? = null,
    val mediaDirectPath: String? = null,
    val mediaKey: ByteArray? = null,
    val mediaFileEncSha256: ByteArray? = null,
    val mediaFileSha256: ByteArray? = null,
    val mediaFileLength: Long? = null,
    val mediaThumbnail: ByteArray? = null,
    val mediaLocalPath: String? = null,
    val mediaFileName: String? = null,
    val status: String = "sent",
    val mediaSeconds: Long? = null,
    val mediaWaveform: ByteArray? = null,

    @ColumnInfo(defaultValue = "0") val mediaAnimated: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isDeleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val deletedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val isForwarded: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val pinnedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val pinExpiresAt: Long = 0L,
    /** Where to download a sound sticker's audio: an encoded media reference. */
    val stickerAudio: ByteArray? = null,
    val stickerAudioPath: String? = null,
    @ColumnInfo(defaultValue = "0") val isEdited: Boolean = false,
    /** What the engine needs to change the caption of a photo or video sent from this phone. */
    val editSource: ByteArray? = null,
    /** Chat addresses mentioned in a text this account sends, comma-separated. */
    val mentions: String? = null,
    val pollOptions: String? = null,
    @ColumnInfo(defaultValue = "0") val pollSelectable: Int = 0
)

package com.whatsgo2.app.core.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "statuses",
    indices = [Index("senderJid"), Index("expiresAt"), Index("fromMe")]
)
data class StatusEntity(
    @PrimaryKey val id: String,
    val senderJid: String,
    val senderName: String,
    val timestamp: Long,
    val fromMe: Boolean,
    val mediaType: String,
    val text: String,
    val backgroundColor: Long,
    val url: String,
    val directPath: String,
    val mediaKey: ByteArray,
    val fileEncSHA256: ByteArray,
    val fileSHA256: ByteArray,
    val fileLength: Long,
    val mimetype: String,
    val thumbnail: ByteArray,
    val localPath: String?,
    val viewed: Boolean,
    val expiresAt: Long,
    @ColumnInfo(defaultValue = "0") val isDeleted: Boolean = false
)

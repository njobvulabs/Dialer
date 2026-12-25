package com.whatsgo2.app.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val chatJid: String,
    val latestMessageId: String
)

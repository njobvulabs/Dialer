package com.whatsgo2.app.core.db

data class ChatSummary(
    val chatJid: String,
    val lastMessage: String,
    val timestamp: Long,
    val fromMe: Boolean,
    val unread: Int,
    val senderJid: String = "",
    val senderName: String? = null,
    val status: String = "sent",
    val mediaType: String? = null,
    val isDeleted: Boolean = false,
    /** The length of a voice note or audio file, in seconds. */
    val mediaSeconds: Long? = null
)
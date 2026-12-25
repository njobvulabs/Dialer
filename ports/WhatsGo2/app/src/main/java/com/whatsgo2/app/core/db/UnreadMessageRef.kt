package com.whatsgo2.app.core.db

data class UnreadMessageRef(
    val messageId: String,
    val senderJid: String
)
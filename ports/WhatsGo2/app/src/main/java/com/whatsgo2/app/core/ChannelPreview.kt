package com.whatsgo2.app.core

/** A channel found by its link. [followed] when it is already in your list. */
data class ChannelPreview(
    val jid: String,
    val name: String,
    val description: String,
    val subscribers: Long,
    val verified: Boolean,
    val followed: Boolean
)

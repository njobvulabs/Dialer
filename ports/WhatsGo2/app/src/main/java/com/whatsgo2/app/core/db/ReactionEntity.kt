package com.whatsgo2.app.core.db

import androidx.room.Entity
import androidx.room.Index

/** One person's reaction to a message. [reactorJid] is "me" for this account's own reaction. */
@Entity(tableName = "reactions", primaryKeys = ["messageId", "reactorJid"], indices = [Index("messageId")])
data class ReactionEntity(
    val messageId: String,
    val reactorJid: String,
    val emoji: String,
    val timestamp: Long
)

/** The reactor id stored for this account, whatever device it reacted from. */
const val OWN_REACTOR = "me"

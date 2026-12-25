package com.whatsgo2.app.core.db

import androidx.room.Entity
import androidx.room.Index

@Entity(tableName = "poll_votes", primaryKeys = ["pollId", "voterJid"], indices = [Index("pollId")])
data class PollVoteEntity(
    val pollId: String,
    val voterJid: String,
    val hashes: String,
    val timestamp: Long
)

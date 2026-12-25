package com.whatsgo2.app.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A sticker sent as a reaction to a message. It is a message of its own on WhatsApp, but is only
 * ever shown under [targetId]. The picture is the [StickerEntity] named by [stickerId].
 */
@Entity(tableName = "sticker_reactions", indices = [Index("targetId")])
data class StickerReactionEntity(
    @PrimaryKey val reactionId: String,
    val targetId: String,
    val reactorJid: String,
    val stickerId: String,
    val timestamp: Long,
    /** Where to download its sound; null for a silent sticker. */
    val soundRef: ByteArray? = null
)

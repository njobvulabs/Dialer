package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StickerReactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reaction: StickerReactionEntity)

    data class Row(
        val reactionId: String, val reactorJid: String, val name: String, val avatarPath: String?,
        val stickerId: String, val stickerPath: String?, val hasSound: Boolean, val timestamp: Long
    )

    /** Who reacted to a message with which sticker, newest first. */
    @Query("""SELECT x.reactionId AS reactionId, x.reactorJid AS reactorJid, COALESCE(c.name, '') AS name,
            c.avatarPath AS avatarPath, x.stickerId AS stickerId, s.localPath AS stickerPath,
            (x.soundRef IS NOT NULL OR s.soundPath IS NOT NULL OR s.soundRef IS NOT NULL) AS hasSound,
            x.timestamp AS timestamp
        FROM sticker_reactions x LEFT JOIN stickers s ON s.id = x.stickerId
            LEFT JOIN contacts c ON c.jid = x.reactorJid
        WHERE x.targetId = :targetId ORDER BY x.timestamp DESC""")
    fun observe(targetId: String): Flow<List<Row>>

    @Query("SELECT COUNT(*) FROM sticker_reactions WHERE targetId = :targetId")
    suspend fun count(targetId: String): Int

    /** Takes a reaction back: its sender revoked it. */
    @Query("DELETE FROM sticker_reactions WHERE reactionId = :reactionId")
    suspend fun remove(reactionId: String)

    /** Drops the reactions of messages that are being deleted. */
    @Query("DELETE FROM sticker_reactions WHERE targetId IN (:targetIds)")
    suspend fun deleteFor(targetIds: List<String>)
}

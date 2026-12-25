package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reaction: ReactionEntity)

    @Query("DELETE FROM reactions WHERE messageId = :messageId AND reactorJid = :reactorJid")
    suspend fun remove(messageId: String, reactorJid: String)

    @Query("SELECT * FROM reactions WHERE messageId = :messageId AND reactorJid = :reactorJid LIMIT 1")
    suspend fun get(messageId: String, reactorJid: String): ReactionEntity?

    @Query("DELETE FROM reactions WHERE messageId IN (:ids)")
    suspend fun deleteFor(ids: List<String>)

    data class Row(val reactorJid: String, val name: String, val avatarPath: String?, val emoji: String, val timestamp: Long)

    /** Who reacted to a message and with what, newest first, with their saved names. */
    @Query("""SELECT r.reactorJid AS reactorJid, COALESCE(c.name, '') AS name, c.avatarPath AS avatarPath,
            r.emoji AS emoji, r.timestamp AS timestamp
        FROM reactions r LEFT JOIN contacts c ON c.jid = r.reactorJid
        WHERE r.messageId = :messageId ORDER BY r.timestamp DESC""")
    fun observe(messageId: String): Flow<List<Row>>
}

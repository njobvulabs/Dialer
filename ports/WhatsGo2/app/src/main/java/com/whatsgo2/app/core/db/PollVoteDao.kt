package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PollVoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(vote: PollVoteEntity)

    @Query("DELETE FROM poll_votes WHERE pollId = :pollId AND voterJid = :voterJid")
    suspend fun remove(pollId: String, voterJid: String)

    @Query("SELECT * FROM poll_votes WHERE pollId = :pollId AND voterJid = :voterJid LIMIT 1")
    suspend fun get(pollId: String, voterJid: String): PollVoteEntity?

    @Query("SELECT * FROM poll_votes WHERE pollId = :pollId ORDER BY timestamp ASC")
    suspend fun forPoll(pollId: String): List<PollVoteEntity>

    @Query("DELETE FROM poll_votes WHERE pollId IN (:ids)")
    suspend fun deleteFor(ids: List<String>)

    data class Row(val voterJid: String, val name: String, val avatarPath: String?, val hashes: String, val timestamp: Long)

    @Query("""SELECT v.voterJid AS voterJid, COALESCE(c.name, '') AS name, c.avatarPath AS avatarPath,
            v.hashes AS hashes, v.timestamp AS timestamp
        FROM poll_votes v LEFT JOIN contacts c ON c.jid = v.voterJid
        WHERE v.pollId = :pollId ORDER BY v.timestamp ASC""")
    fun observe(pollId: String): Flow<List<Row>>
}

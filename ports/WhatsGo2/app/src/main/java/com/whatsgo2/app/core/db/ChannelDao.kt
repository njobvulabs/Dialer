package com.whatsgo2.app.core.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChannelDao {
    @Query("SELECT * FROM channels ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ChannelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(channel: ChannelEntity)

    @Query("SELECT jid FROM channels")
    suspend fun allJids(): List<String>

    @Query("DELETE FROM channels WHERE jid IN (:jids)")
    suspend fun deleteByJids(jids: List<String>)
    @Query("UPDATE channels SET muted = :muted WHERE jid = :jid")
    suspend fun setMuted(jid: String, muted: Boolean)

    @Query("SELECT * FROM channels WHERE jid = :jid LIMIT 1")
    fun observeByJid(jid: String): Flow<ChannelEntity?>

    @Query("SELECT * FROM channels WHERE jid = :jid LIMIT 1")
    suspend fun getByJid(jid: String): ChannelEntity?
}

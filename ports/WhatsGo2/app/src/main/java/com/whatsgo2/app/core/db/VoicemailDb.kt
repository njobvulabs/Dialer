package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "voicemails", indices = [Index("createdAt")])
data class VoicemailEntity(
    @PrimaryKey val callId: String,
    val peerJid: String,
    val path: String,
    val durationSec: Int,
    val createdAt: Long,
    val heard: Boolean
)

@Dao
interface VoicemailDao {
    @Query("SELECT * FROM voicemails ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VoicemailEntity>>

    @Query("SELECT COUNT(*) FROM voicemails WHERE heard = 0")
    fun observeUnheard(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: VoicemailEntity)

    @Query("UPDATE voicemails SET heard = 1 WHERE callId = :id")
    suspend fun markHeard(id: String)

    @Query("SELECT path FROM voicemails WHERE callId IN (:ids)")
    suspend fun paths(ids: List<String>): List<String>

    @Query("DELETE FROM voicemails WHERE callId IN (:ids)")
    suspend fun delete(ids: List<String>)
}

package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** How a call in the log ended, from your point of view. Stored as its name. */
enum class CallOutcome {
    /** Someone picked up (incoming or outgoing). */
    ANSWERED,
    /** An incoming call you didn't pick up, including ones that arrived while you were offline. */
    MISSED,
    /** An incoming call you declined. */
    DECLINED,
    /** An outgoing call nobody picked up, or that you cancelled. */
    UNANSWERED,
    /** A group voice chat started in one of your groups. It doesn't ring. */
    VOICE_CHAT;

    companion object {
        fun of(name: String): CallOutcome = entries.firstOrNull { it.name == name } ?: MISSED
    }
}

/** One finished call. Written once, when the call ends (or when an offer is only logged). */
@Entity(tableName = "call_log", indices = [Index("startedAt")])
data class CallLogEntity(
    @PrimaryKey val callId: String,
    /** The other person for a 1:1 call; the caller for a group call. */
    val peerJid: String,
    /** The group a group call or voice chat belongs to, when it started from a group chat. */
    val groupJid: String?,
    val isGroup: Boolean,
    val isVideo: Boolean,
    val incoming: Boolean,
    val outcome: String,
    /** Wall-clock start, in milliseconds. */
    val startedAt: Long,
    val durationSec: Long
)

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_log ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 500): Flow<List<CallLogEntity>>

    /** Keeps an existing row: the engine can report the same offer twice. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: CallLogEntity)

    @Query("DELETE FROM call_log WHERE callId IN (:ids)")
    suspend fun delete(ids: List<String>)

    @Query("DELETE FROM call_log")
    suspend fun clear()
}

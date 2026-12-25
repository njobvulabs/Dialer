package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "message_receipts", primaryKeys = ["messageId", "jid"])
data class ReceiptEntity(
    val messageId: String,
    val jid: String,
    val deliveredAt: Long,
    val readAt: Long,
    @androidx.room.ColumnInfo(defaultValue = "0") val playedAt: Long = 0
)

@Dao
interface ReceiptDao {

    @Query(
        """
        INSERT INTO message_receipts (messageId, jid, deliveredAt, readAt, playedAt)
        VALUES (:messageId, :jid, :delivered, :read, :played)
        ON CONFLICT(messageId, jid) DO UPDATE SET
            deliveredAt = CASE WHEN deliveredAt = 0 AND :delivered > 0 THEN :delivered ELSE deliveredAt END,
            readAt = CASE WHEN readAt = 0 AND :read > 0 THEN :read ELSE readAt END,
            playedAt = CASE WHEN playedAt = 0 AND :played > 0 THEN :played ELSE playedAt END
        """
    )
    suspend fun upsert(messageId: String, jid: String, delivered: Long, read: Long, played: Long)

    @Query("SELECT * FROM message_receipts WHERE messageId = :messageId")
    fun observe(messageId: String): Flow<List<ReceiptEntity>>

    @Query("SELECT COUNT(*) FROM message_receipts WHERE messageId = :messageId AND playedAt > 0")
    fun observePlayedCount(messageId: String): Flow<Int>

    /** Keeps the latest time someone joined, under a group's own key. */
    @Query(
        """
        INSERT INTO message_receipts (messageId, jid, deliveredAt, readAt, playedAt)
        VALUES (:key, :jid, :at, 0, 0)
        ON CONFLICT(messageId, jid) DO UPDATE SET deliveredAt = MAX(deliveredAt, :at)
        """
    )
    suspend fun noteJoined(key: String, jid: String, at: Long)

    @Query("SELECT * FROM message_receipts WHERE messageId = :messageId")
    suspend fun forMessage(messageId: String): List<ReceiptEntity>

    @Query("DELETE FROM message_receipts WHERE messageId IN (:ids)")
    suspend fun deleteFor(ids: List<String>)
}
package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_state")
data class ChatStateEntity(
    @PrimaryKey val chatJid: String,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val pinnedAt: Long
)

@Dao
interface ChatStateDao {
    @Query("SELECT EXISTS(SELECT 1 FROM chat_state WHERE chatJid = :jid AND isArchived = 1)")
    suspend fun isArchived(jid: String): Boolean

    @Query("SELECT * FROM chat_state")
    fun observeAll(): Flow<List<ChatStateEntity>>

    @Query(
        """INSERT INTO chat_state (chatJid, isPinned, isArchived, pinnedAt)
           VALUES (:jid, 0, :archived, 0)
           ON CONFLICT(chatJid) DO UPDATE SET isArchived = :archived"""
    )
    suspend fun setArchived(jid: String, archived: Boolean)

    @Query(
        """INSERT INTO chat_state (chatJid, isPinned, isArchived, pinnedAt)
           VALUES (:jid, :pinned, 0, :at)
           ON CONFLICT(chatJid) DO UPDATE SET isPinned = :pinned, pinnedAt = :at"""
    )
    suspend fun setPinned(jid: String, pinned: Boolean, at: Long)

    @Query("DELETE FROM chat_state WHERE chatJid = :jid")
    suspend fun clear(jid: String)
}
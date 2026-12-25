package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** What a message (or its caption) said until an edit replaced it. */
@Entity(tableName = "message_edits", indices = [Index("messageId")])
data class EditHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String,
    val text: String,
    val replacedAt: Long
)

@Dao
interface EditHistoryDao {
    @Insert
    suspend fun insert(version: EditHistoryEntity)

    /** The earlier versions of a message, newest first. */
    @Query("SELECT * FROM message_edits WHERE messageId = :messageId ORDER BY id DESC")
    fun observe(messageId: String): Flow<List<EditHistoryEntity>>
}

/** Earlier versions go when their message goes. */
fun createEditHistoryTriggers(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TRIGGER IF NOT EXISTS message_edits_delete AFTER DELETE ON messages BEGIN " +
            "DELETE FROM message_edits WHERE messageId = OLD.messageId; END"
    )
}

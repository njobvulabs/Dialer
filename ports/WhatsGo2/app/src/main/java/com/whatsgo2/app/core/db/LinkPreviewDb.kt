package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.sqlite.db.SupportSQLiteDatabase

/** The card shown with a link in a text message. [url] is the link as written in the text. */
@Entity(tableName = "link_previews")
data class LinkPreviewEntity(
    @PrimaryKey val messageId: String,
    val url: String,
    val title: String,
    val description: String,
    val thumbnail: ByteArray?
)

@Dao
interface LinkPreviewDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preview: LinkPreviewEntity)

    @Query("SELECT * FROM link_previews WHERE messageId = :messageId")
    suspend fun get(messageId: String): LinkPreviewEntity?

    /** Follows a message to its new id once it has been sent. */
    @Query("UPDATE OR IGNORE link_previews SET messageId = :newId WHERE messageId = :oldId")
    suspend fun move(oldId: String, newId: String)
}

/**
 * Drops a preview with its message, and when the message's text changes. Replacing a message row
 * with the same id fires neither, so a preview may be stored before or after its message.
 */
fun createLinkPreviewTriggers(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TRIGGER IF NOT EXISTS link_preview_message_deleted AFTER DELETE ON messages " +
            "BEGIN DELETE FROM link_previews WHERE messageId = old.messageId; END"
    )
    db.execSQL(
        "CREATE TRIGGER IF NOT EXISTS link_preview_text_changed AFTER UPDATE OF text ON messages " +
            "WHEN old.text <> new.text " +
            "BEGIN DELETE FROM link_previews WHERE messageId = old.messageId; END"
    )
}

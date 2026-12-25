package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** An incoming message that could not be stored, kept so a later start or version can try again. */
@Entity(tableName = "parked_messages")
class ParkedMessageEntity(
    @PrimaryKey val messageId: String,
    val payload: ByteArray,
    val error: String,
    val parkedAt: Long
)

@Dao
interface ParkedMessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(message: ParkedMessageEntity)

    @Query("SELECT messageId FROM parked_messages ORDER BY parkedAt")
    suspend fun ids(): List<String>

    @Query("SELECT * FROM parked_messages WHERE messageId = :messageId")
    suspend fun get(messageId: String): ParkedMessageEntity?

    @Query("DELETE FROM parked_messages WHERE messageId = :messageId")
    suspend fun delete(messageId: String)
}

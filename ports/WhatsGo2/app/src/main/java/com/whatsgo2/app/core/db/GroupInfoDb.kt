package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** The last known details of a group, so group info shows at once and works offline. */
@Entity(tableName = "group_info")
data class GroupInfoEntity(
    @PrimaryKey val jid: String,
    /** [com.whatsgo2.app.core.GroupInfoData] as JSON. */
    val json: String,
    /** When it was fetched from the server, in milliseconds; 0 once something changed since. */
    val fetchedAt: Long
)

@Dao
interface GroupInfoDao {
    @Query("SELECT * FROM group_info WHERE jid = :jid")
    suspend fun get(jid: String): GroupInfoEntity?

    @Query("SELECT * FROM group_info WHERE jid = :jid")
    fun observe(jid: String): Flow<GroupInfoEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: GroupInfoEntity)
}

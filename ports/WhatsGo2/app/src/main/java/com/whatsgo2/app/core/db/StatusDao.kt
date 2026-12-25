package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StatusDao {

    @Query("SELECT * FROM statuses ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<StatusEntity>>

    @Query("SELECT * FROM statuses WHERE expiresAt > :now ORDER BY timestamp DESC")
    fun observeActive(now: Long = System.currentTimeMillis()): Flow<List<StatusEntity>>

    @Query("SELECT * FROM statuses WHERE senderJid = :senderJid AND expiresAt > :now ORDER BY timestamp ASC")
    suspend fun getBySender(senderJid: String, now: Long = System.currentTimeMillis()): List<StatusEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(status: StatusEntity)

    @Query("UPDATE statuses SET isDeleted = 1 WHERE id = :id")
    suspend fun markDeleted(id: String)

    @Query("UPDATE statuses SET viewed = 1 WHERE id = :id")
    suspend fun markViewed(id: String)

    @Query("UPDATE statuses SET localPath = :path WHERE id = :id")
    suspend fun setLocalPath(id: String, path: String)

    @Query("DELETE FROM statuses WHERE expiresAt <= :now")
    suspend fun deleteExpired(now: Long = System.currentTimeMillis())

    @Query("SELECT localPath FROM statuses WHERE expiresAt <= :now AND localPath IS NOT NULL")
    suspend fun expiredLocalPaths(now: Long): List<String>

    @Query("DELETE FROM status_viewers WHERE statusId IN (SELECT id FROM statuses WHERE expiresAt <= :now)")
    suspend fun deleteExpiredViewers(now: Long)

    @Query("DELETE FROM reactions WHERE messageId IN (SELECT id FROM statuses WHERE expiresAt <= :now)")
    suspend fun deleteExpiredReactions(now: Long)

    @Query("DELETE FROM status_viewers WHERE statusId = :id")
    suspend fun deleteViewers(id: String)

    @Query("DELETE FROM statuses WHERE id = :id")
    suspend fun deleteById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertViewer(viewer: StatusViewerEntity)

    @Query("SELECT * FROM status_viewers WHERE statusId = :statusId ORDER BY viewedAt DESC")
    fun observeViewers(statusId: String): Flow<List<StatusViewerEntity>>

    @Query("SELECT COUNT(*) FROM status_viewers WHERE statusId = :statusId")
    suspend fun getViewerCount(statusId: String): Int

    data class ViewerRow(val jid: String, val name: String, val avatarPath: String?, val viewedAt: Long)

    /** Who saw a status, newest first, with their saved names. */
    @Query("""SELECT v.viewerJid AS jid, COALESCE(c.name, '') AS name, c.avatarPath AS avatarPath, v.viewedAt AS viewedAt
        FROM status_viewers v LEFT JOIN contacts c ON c.jid = v.viewerJid
        WHERE v.statusId = :statusId ORDER BY v.viewedAt DESC""")
    fun observeViewerRows(statusId: String): Flow<List<ViewerRow>>

    data class ViewerCount(val statusId: String, val count: Int)

    @Query("SELECT statusId, COUNT(*) AS count FROM status_viewers GROUP BY statusId")
    fun observeViewerCounts(): Flow<List<ViewerCount>>

    @Query("SELECT * FROM statuses WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StatusEntity?
}

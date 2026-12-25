package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StickerDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(sticker: StickerEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM stickers WHERE isFavorite = 1 AND length(fileSha256) = 0 AND (localPath IS NULL OR localPath = ''))")
    suspend fun hasFavoritesMissingHash(): Boolean

    @Query("SELECT * FROM stickers WHERE isFavorite = 1 ORDER BY receivedAt DESC")
    fun observeFavorites(): Flow<List<StickerEntity>>

    @Query("""SELECT id FROM stickers WHERE soundRef IS NOT NULL OR soundPath IS NOT NULL
        UNION SELECT s.id FROM stickers s JOIN messages m ON ((length(s.fileEncSha256) > 0 AND m.mediaFileEncSha256 = s.fileEncSha256) OR (s.localPath IS NOT NULL AND m.mediaLocalPath = s.localPath))
        WHERE m.mediaType = 'sticker' AND m.isDeleted = 0 AND (m.stickerAudio IS NOT NULL OR m.stickerAudioPath IS NOT NULL)""")
    fun observeSoundStickerIds(): Flow<List<String>>

    @Query("SELECT * FROM stickers WHERE lastUsed > 0 ORDER BY lastUsed DESC LIMIT 30")
    fun observeRecent(): Flow<List<StickerEntity>>

    @Query("SELECT * FROM stickers WHERE isFavorite = 0 ORDER BY receivedAt DESC LIMIT 200")
    fun observeReceived(): Flow<List<StickerEntity>>

    @Query("UPDATE stickers SET url = :url, directPath = :directPath, mediaKey = :mediaKey, fileEncSha256 = :encSha, fileLength = :length WHERE length(:sha) > 0 AND fileSha256 = :sha")
    suspend fun refreshLink(sha: ByteArray, url: String, directPath: String, mediaKey: ByteArray, encSha: ByteArray, length: Long): Int

    @Query("UPDATE stickers SET url = :url, directPath = :directPath, mediaKey = :mediaKey, fileSha256 = :sha, fileLength = :length WHERE id = :id AND length(:sha) > 0")
    suspend fun updateDownloadDetails(id: String, url: String, directPath: String, mediaKey: ByteArray, sha: ByteArray, length: Long)

    @Query("SELECT * FROM stickers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StickerEntity?

    @Query("SELECT * FROM stickers WHERE localPath = :path LIMIT 1")
    suspend fun getByPath(path: String): StickerEntity?

    @Query("UPDATE stickers SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("DELETE FROM stickers WHERE id = :id AND isFavorite = 0")
    suspend fun removeReceived(id: String)

    @Query("UPDATE stickers SET lastUsed = :ts WHERE id = :id")
    suspend fun touch(id: String, ts: Long)

    @Query("UPDATE stickers SET soundRef = :ref WHERE id = :id AND soundRef IS NULL")
    suspend fun setSoundRefIfMissing(id: String, ref: ByteArray)

    @Query("UPDATE stickers SET soundPath = :path WHERE id = :id")
    suspend fun setSoundPath(id: String, path: String)

    /** Every sticker with this picture, whichever upload of it each one points at. */
    @Query("SELECT * FROM stickers WHERE length(:sha) > 0 AND fileSha256 = :sha ORDER BY receivedAt DESC")
    suspend fun findByContent(sha: ByteArray): List<StickerEntity>

    @Query("UPDATE stickers SET localPath = :path WHERE id = :id")
    suspend fun setLocalPath(id: String, path: String)
}

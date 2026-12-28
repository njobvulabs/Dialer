package com.whatsgo2.app.core.db

import com.whatsgo2.app.core.GROUP_AUDIO_SQL
import com.whatsgo2.app.core.OWN_GROUP_SQL
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("DELETE FROM messages WHERE chatJid = :chatJid")
    suspend fun deleteChat(chatJid: String)

    /** Marks every post of a channel this account runs as its own. */
    @Query("UPDATE messages SET fromMe = 1, isRead = 1 WHERE chatJid = :chatJid AND fromMe = 0")
    suspend fun claimChannelPosts(chatJid: String)

    @Query("DELETE FROM message_receipts WHERE messageId IN (SELECT messageId FROM messages WHERE chatJid = :chatJid)")
    suspend fun deleteReceiptsForChat(chatJid: String)

    @Query("SELECT MAX(timestamp) FROM messages WHERE chatJid = :chatJid")
    suspend fun lastTimestamp(chatJid: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity)

    /** For rows with a stable id that may arrive twice, such as group notices. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MessageEntity)

    @Query("SELECT * FROM messages WHERE chatJid = :chatJid ORDER BY timestamp ASC, rowid ASC")
    fun messagesForChat(chatJid: String): Flow<List<MessageEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE chatJid = :chatJid)")
    suspend fun hasChat(chatJid: String): Boolean

    @Query("SELECT DISTINCT chatJid FROM messages ORDER BY timestamp DESC")
    fun allChatJids(): Flow<List<String>>

    @Query("""
    SELECT COALESCE(m.chatJid, '') AS chatJid,
           COALESCE(m.text, '') AS lastMessage,
           COALESCE(m.timestamp, 0) AS timestamp,
           COALESCE(m.fromMe, 0) AS fromMe,
           COALESCE(m.senderJid, '') AS senderJid,
           c.name AS senderName,
           COALESCE(m.status, 'sent') AS status,
           m.mediaType AS mediaType,
           COALESCE(m.isDeleted, 0) AS isDeleted,
           m.mediaSeconds AS mediaSeconds,
           (SELECT COUNT(*) FROM messages u
            WHERE u.chatJid = m.chatJid AND u.fromMe = 0 AND u.isRead = 0) AS unread
    FROM chats ch
    JOIN messages m ON m.messageId = ch.latestMessageId
    LEFT JOIN contacts c ON c.jid = m.senderJid
    ORDER BY m.timestamp DESC, m.rowid DESC
""")
    fun observeChatSummaries(): Flow<List<ChatSummary>>
    @Query("UPDATE messages SET isRead = 1 WHERE chatJid = :chatJid AND fromMe = 0")
    suspend fun markChatRead(chatJid: String)

    @Query("UPDATE messages SET isRead = 1 WHERE chatJid = :chatJid AND fromMe = 0 AND isRead = 0 AND messageId IN (:ids)")
    suspend fun markReadByIds(chatJid: String, ids: List<String>)

    @Query("""
UPDATE messages SET isRead = 1
WHERE fromMe = 0 AND isRead = 0
AND chatJid = (SELECT chatJid FROM messages WHERE messageId = :id LIMIT 1)
AND timestamp <= (SELECT timestamp FROM messages WHERE messageId = :id LIMIT 1)
""")
    suspend fun markReadUpTo(id: String)

    @Query("SELECT * FROM messages WHERE mediaType = 'sticker' AND isDeleted = 0 AND (stickerAudio IS NOT NULL OR stickerAudioPath IS NOT NULL) AND ((length(:encSha) > 0 AND mediaFileEncSha256 = :encSha) OR (length(:path) > 0 AND mediaLocalPath = :path)) ORDER BY timestamp DESC LIMIT 1")
    suspend fun findSoundSticker(encSha: ByteArray, path: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE messageId = :messageId LIMIT 1")
    suspend fun getById(messageId: String): MessageEntity?

    /** The oldest message in a chat that came from WhatsApp (not one still being sent, not a notice). */
    @Query("""SELECT * FROM messages WHERE chatJid = :chatJid AND messageId NOT LIKE 'local\_%' ESCAPE '\'
        AND (mediaType IS NULL OR mediaType != 'system') ORDER BY timestamp ASC, rowid ASC LIMIT 1""")
    suspend fun oldestRemote(chatJid: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE messageId = :messageId LIMIT 1")
    fun observeById(messageId: String): Flow<MessageEntity?>

    @Query("UPDATE messages SET messageId = :newId, timestamp = :newTimestamp WHERE messageId = :oldId")
    suspend fun reconcileMessageId(oldId: String, newId: String, newTimestamp: Long)

    @Query("""
        UPDATE messages SET text = '', mediaCaption = NULL, mediaLocalPath = NULL, mediaWaveform = NULL,
            mediaUrl = NULL, mediaDirectPath = NULL, mediaKey = NULL,
            mediaFileEncSha256 = NULL, mediaFileSha256 = NULL, mediaFileLength = NULL
        WHERE messageId = :id AND fromMe = 1
    """)
    suspend fun clearSentViewOncePayload(id: String)

    @Query("""
        UPDATE messages SET mediaType = mediaType || '_opened', text = '', mediaCaption = NULL,
            mediaLocalPath = NULL, mediaUrl = NULL, mediaDirectPath = NULL, mediaKey = NULL,
            mediaFileEncSha256 = NULL, mediaFileSha256 = NULL, mediaFileLength = NULL
        WHERE messageId = :id AND chatJid = :chatJid AND fromMe = 0 AND isDeleted = 0 AND mediaType = :type
    """)
    suspend fun consumeViewOnce(id: String, chatJid: String, type: String): Int

    /** Erases the content of every view-once message this account has finished sending. */
    @Query("""
        UPDATE messages SET text = '', mediaCaption = NULL, mediaLocalPath = NULL, mediaWaveform = NULL,
            mediaUrl = NULL, mediaDirectPath = NULL, mediaKey = NULL,
            mediaFileEncSha256 = NULL, mediaFileSha256 = NULL, mediaFileLength = NULL
        WHERE fromMe = 1 AND mediaType IN ('text_once', 'image_once', 'video_once', 'voice_once')
            AND status NOT IN ('sending', 'failed')
    """)
    suspend fun clearAllSentViewOncePayloads()

    /** Records the saved copy of a view-once attachment. */
    @Query("""
        UPDATE messages SET mediaLocalPath = :path
        WHERE messageId = :id AND (isDeleted = 0 OR :keepDeleted) AND mediaType = :type
    """)
    suspend fun keepViewOnce(id: String, type: String, path: String, keepDeleted: Boolean): Int

    /** Files already on this phone holding the content with this hash. View-once copies are never lent. */
    @Query("""
        SELECT mediaLocalPath FROM messages
        WHERE mediaFileSha256 = :sha AND mediaLocalPath IS NOT NULL AND mediaType NOT LIKE '%once%'
    """)
    suspend fun localCopies(sha: ByteArray): List<String>

    /** Files of messages sent from this phone, which have no hash recorded. */
    @Query("""
        SELECT mediaLocalPath FROM messages
        WHERE fromMe = 1 AND mediaType = :type AND mediaLocalPath IS NOT NULL
            AND (mediaFileSha256 IS NULL OR length(mediaFileSha256) = 0)
        ORDER BY timestamp DESC, rowid DESC
    """)
    suspend fun unhashedSentFiles(type: String): List<String>

    /** Gives a downloaded file to every other message waiting for the same content. */
    @Query("""
        UPDATE messages SET mediaLocalPath = :path
        WHERE mediaFileSha256 = :sha AND mediaLocalPath IS NULL AND isDeleted = 0
            AND mediaType NOT LIKE '%once%'
    """)
    suspend fun shareLocalCopy(sha: ByteArray, path: String)

    /** View-once attachments that can still be downloaded and have no saved copy. */
    @Query("""
        SELECT messageId FROM messages
        WHERE mediaType IN ('image_once', 'video_once', 'voice_once') AND (isDeleted = 0 OR :keepDeleted)
            AND mediaLocalPath IS NULL AND length(mediaKey) > 0
        ORDER BY timestamp DESC, rowid DESC LIMIT :limit
    """)
    suspend fun unsavedViewOnce(limit: Int, keepDeleted: Boolean): List<String>

    @Query("""
        SELECT mediaLocalPath FROM messages
        WHERE mediaType IN ('image_once', 'video_once', 'voice_once') AND mediaLocalPath IS NOT NULL
            AND (isDeleted = 0 OR :keepDeleted)
    """)
    suspend fun viewOnceSavedPaths(keepDeleted: Boolean): List<String>

    /** Replaces the text of a message, or the caption of one with media. */
    @Query("""UPDATE messages SET text = :text, isEdited = 1,
            mediaCaption = CASE WHEN mediaType IS NULL THEN mediaCaption ELSE :text END
        WHERE messageId = :id AND isDeleted = 0
            AND (mediaType IS NULL OR mediaType IN ('image', 'video', 'document'))""")
    suspend fun applyEdit(id: String, text: String)

    @Query("UPDATE messages SET editSource = :source WHERE messageId = :id")
    suspend fun setEditSource(id: String, source: ByteArray)

    /** The newest messages that carried this sticker picture. */
    @Query("SELECT * FROM messages WHERE mediaType = 'sticker' AND isDeleted = 0 AND ((length(:sha) > 0 AND mediaFileSha256 = :sha) OR (length(:encSha) > 0 AND mediaFileEncSha256 = :encSha)) ORDER BY timestamp DESC LIMIT 8")
    suspend fun findStickerMessages(sha: ByteArray, encSha: ByteArray): List<MessageEntity>

    @Query("UPDATE messages SET mediaLocalPath = :path WHERE messageId = :messageId")
    suspend fun setLocalPath(messageId: String, path: String)

    @Query("UPDATE messages SET stickerAudioPath = :path WHERE messageId = :messageId")
    suspend fun setStickerAudioPath(messageId: String, path: String)

    /** Takes a failed message for sending again; 0 when someone else already has. */
    @Query("UPDATE messages SET status = 'sending' WHERE messageId = :messageId AND status = 'failed'")
    suspend fun claimRetry(messageId: String): Int

    @Query("UPDATE messages SET status = :status WHERE messageId = :messageId")
    suspend fun setStatus(messageId: String, status: String)

    /** Never moves a status backwards. One member's receipt only shows a group message was sent. */
    @Query("""UPDATE messages SET status =
            CASE WHEN :status IN ('delivered', 'read') AND $OWN_GROUP_SQL THEN 'sent' ELSE :status END
        WHERE messageId = :messageId AND
        (CASE status WHEN 'read' THEN 3 WHEN 'delivered' THEN 2 WHEN 'sent' THEN 1 ELSE 0 END) <
        (CASE WHEN :status IN ('delivered', 'read') AND $OWN_GROUP_SQL THEN 1
            ELSE (CASE :status WHEN 'read' THEN 3 WHEN 'delivered' THEN 2 WHEN 'sent' THEN 1 ELSE 0 END) END)""")
    suspend fun advanceStatus(messageId: String, status: String)

    @Query("UPDATE messages SET status = 'read' WHERE messageId = :messageId AND status IN ('sent', 'delivered')")
    suspend fun markSeenByAll(messageId: String)

    @Query("UPDATE messages SET status = 'delivered' WHERE messageId = :messageId AND status = 'sent'")
    suspend fun markDeliveredByAll(messageId: String)

    /** Everyone has read it. Group audio stays grey until everyone has played it. */
    @Query("""UPDATE messages SET status = 'read'
        WHERE messageId = :messageId AND status IN ('sent', 'delivered') AND NOT $GROUP_AUDIO_SQL""")
    suspend fun markReadByAll(messageId: String)

    @Query("DELETE FROM messages WHERE messageId = :id")
    suspend fun deleteById(id: String)

    // app killed mid-send -> would show "sending" forever
    @Query("""UPDATE messages SET status = 'failed'
              WHERE status = 'sending' AND fromMe = 1""")
    suspend fun failStaleSending()

    @Query("""DELETE FROM messages WHERE mediaType = 'system' AND messageId LIKE 'identity\_%' ESCAPE '\'""")
    suspend fun removeSecurityCodeNotices()

    @Query("""
    SELECT messageId, senderJid FROM messages
    WHERE chatJid = :chatJid AND fromMe = 0 AND isRead = 0
""")
    suspend fun getUnreadIncoming(chatJid: String): List<UnreadMessageRef>

    @Query("""
    UPDATE messages SET isRead = 1
    WHERE chatJid = :chatJid AND fromMe = 0 AND isRead = 0
    AND messageId NOT IN (
        SELECT messageId FROM messages
        WHERE chatJid = :chatJid AND fromMe = 0 AND (mediaType IS NULL OR mediaType != 'system')
        ORDER BY timestamp DESC LIMIT :unread
    )
""")
    suspend fun applyHistoryUnread(chatJid: String, unread: Int)

    @Query("""
    UPDATE messages SET isRead = 0
    WHERE messageId IN (
        SELECT messageId FROM messages
        WHERE chatJid = :chatJid AND fromMe = 0 AND (mediaType IS NULL OR mediaType != 'system')
        ORDER BY timestamp DESC LIMIT :unread
    )
""")
    suspend fun markNewestUnread(chatJid: String, unread: Int)

    @Query("SELECT messageId FROM messages WHERE isRead = 1 AND messageId IN (:ids)")
    suspend fun readIds(ids: List<String>): List<String>

    @Query("UPDATE messages SET isRead = 1 WHERE chatJid = :chatJid AND fromMe = 0 AND isRead = 0 AND timestamp <= :ts")
    suspend fun markChatReadUpTo(chatJid: String, ts: Long)

    @Query("""
    SELECT m.messageId AS messageId, m.chatJid AS chatJid, m.senderJid AS senderJid,
           m.text AS text, m.timestamp AS timestamp, m.fromMe AS fromMe,
           m.isRead AS isRead, m.status AS status,
           m.quotedId AS quotedId, m.quotedText AS quotedText, m.quotedSenderJid AS quotedSenderJid,
           m.mediaType AS mediaType, m.mediaCaption AS mediaCaption,
           m.mediaLocalPath AS mediaLocalPath, m.mediaThumbnail AS mediaThumbnail,
           m.mediaSeconds AS mediaSeconds, m.mediaWaveform AS mediaWaveform, m.mediaAnimated AS mediaAnimated,
           m.mediaFileName AS mediaFileName, m.mediaMimetype AS mediaMimetype,
           m.mediaFileLength AS mediaFileLength,
           m.isDeleted AS isDeleted, m.deletedAt AS deletedAt, m.isForwarded AS isForwarded, m.isPinned AS isPinned,
           (m.stickerAudio IS NOT NULL OR m.stickerAudioPath IS NOT NULL) AS hasSound,
           m.stickerAudioPath AS stickerAudioPath,
           m.isEdited AS isEdited,
           (m.editSource IS NOT NULL OR COALESCE(length(m.mediaKey), 0) > 0) AS hasEditSource,
           (SELECT group_concat(r.emoji || char(31) || (r.reactorJid = 'me'), char(30))
              FROM reactions r WHERE r.messageId = m.messageId) AS reactions,
           (SELECT group_concat(x.reactionId || char(31) || x.stickerId || char(31) ||
                  COALESCE(s.localPath, '') || char(31) || (x.reactorJid = 'me'), char(30))
              FROM sticker_reactions x LEFT JOIN stickers s ON s.id = x.stickerId
              WHERE x.targetId = m.messageId) AS stickerReactions,
           m.pollOptions AS pollOptions, m.pollSelectable AS pollSelectable,
           (SELECT group_concat(v.voterJid || char(31) || v.hashes || char(31) || (v.voterJid = 'me') || char(31) ||
                  COALESCE(vc.name, '') || char(31) || COALESCE(vc.avatarPath, ''), char(30))
              FROM poll_votes v LEFT JOIN contacts vc ON vc.jid = v.voterJid
              WHERE v.pollId = m.messageId ORDER BY v.timestamp) AS pollVotes,
           c.name AS senderName,
           q.text AS origText, q.fromMe AS origFromMe, q.senderJid AS origSenderJid,
           q.mediaType AS origMediaType, qc.name AS origSenderName,
           lp.url AS previewUrl, lp.title AS previewTitle, lp.description AS previewDescription,
           lp.thumbnail AS previewThumbnail
    FROM messages m
    LEFT JOIN contacts c  ON c.jid = m.senderJid
    LEFT JOIN messages q  ON q.messageId = m.quotedId
    LEFT JOIN contacts qc ON qc.jid = q.senderJid
    LEFT JOIN link_previews lp ON lp.messageId = m.messageId
    WHERE m.chatJid = :chatJid
    ORDER BY m.timestamp DESC, m.rowid DESC
    LIMIT :limit
""")
    fun observeRecent(chatJid: String, limit: Int): Flow<List<MessageRow>>

    data class LocalState(
        val messageId: String, val mediaLocalPath: String?, val status: String, val isRead: Boolean,
        val isDeleted: Boolean, val isForwarded: Boolean, val isPinned: Boolean,
        val pinnedAt: Long, val pinExpiresAt: Long, val mediaType: String?, val stickerAudioPath: String?,
        val stickerAudio: ByteArray?, val text: String, val mediaCaption: String?, val isEdited: Boolean,
        val editSource: ByteArray?, val fromMe: Boolean
    )

    @Query("SELECT messageId, mediaLocalPath, status, isRead, isDeleted, isForwarded, isPinned, pinnedAt, pinExpiresAt, mediaType, stickerAudioPath, stickerAudio, text, mediaCaption, isEdited, editSource, fromMe FROM messages WHERE messageId IN (:ids)")
    suspend fun localState(ids: List<String>): List<LocalState>

    @Query("UPDATE messages SET isDeleted = 1, deletedAt = :deletedAt, isPinned = 0 WHERE messageId = :id")
    suspend fun markDeleted(id: String, deletedAt: Long)

    @Query("SELECT messageId FROM messages WHERE chatJid = :chatJid AND timestamp <= :timestamp AND messageId NOT LIKE 'local\\_%' ESCAPE '\\'")
    suspend fun idsUpTo(chatJid: String, timestamp: Long): List<String>

    @Query("UPDATE messages SET mediaDirectPath = :directPath WHERE messageId = :messageId")
    suspend fun setDirectPath(messageId: String, directPath: String)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE chatJid = :chatJid)")
    suspend fun chatExists(chatJid: String): Boolean

    @Query("DELETE FROM messages WHERE messageId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM messages WHERE messageId IN (:ids) ORDER BY timestamp ASC, rowid ASC")
    suspend fun getByIds(ids: List<String>): List<MessageEntity>

    @Query("UPDATE messages SET isForwarded = 1 WHERE messageId = :id")
    suspend fun setForwarded(id: String)

    @Query("UPDATE messages SET isPinned = :pinned, pinnedAt = :at, pinExpiresAt = :expires WHERE messageId = :id")
    suspend fun setPinned(id: String, pinned: Boolean, at: Long, expires: Long)

    @Query("UPDATE messages SET isPinned = 0 WHERE isPinned = 1 AND pinExpiresAt > 0 AND pinExpiresAt <= :now")
    suspend fun expirePins(now: Long)

    @Query("""SELECT COUNT(*) FROM messages WHERE chatJid = :chatJid AND isPinned = 1 AND isDeleted = 0
    AND (pinExpiresAt = 0 OR pinExpiresAt > :now)""")
    suspend fun countPinned(chatJid: String, now: Long): Int

    data class PinRow(
        val messageId: String, val text: String, val mediaType: String?, val mediaCaption: String?,
        val mediaFileName: String?, val fromMe: Boolean, val pinExpiresAt: Long
    )

    @Query("""SELECT messageId, text, mediaType, mediaCaption, mediaFileName, fromMe, pinExpiresAt
    FROM messages WHERE chatJid = :chatJid AND isPinned = 1 AND isDeleted = 0 ORDER BY pinnedAt DESC""")
    fun observePinned(chatJid: String): Flow<List<PinRow>>
}

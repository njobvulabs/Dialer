package com.whatsgo2.app.data

import com.whatsgo2.app.core.ViewOnceKind

import androidx.room.withTransaction
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.db.MessageEntity
import com.whatsgo2.app.engine.MessageSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import java.util.UUID

/** Decides what happens to the content of a view-once message once it has been sent. */
fun interface SentViewOnceHandler {
    /**
     * Calls [commit] with whether [message], now known as [id], keeps its content and, for a kept
     * attachment, the file it is kept in.
     */
    suspend fun handle(message: MessageEntity, id: String, commit: suspend (keep: Boolean, path: String?) -> Unit)
}

class MessageRepository(
    private val db: AppDatabase,
    private val sender: MessageSender,
    private val sentViewOnce: SentViewOnceHandler = SentViewOnceHandler { _, _, commit -> commit(false, null) },
    /** Called with the chat of each message that went out, and the message it quoted, if any. */
    private val onSent: (chatJid: String, quotedId: String?) -> Unit = { _, _ -> }
) {
    private val chatLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun <T> inOrder(chatJid: String, block: suspend () -> T): T =
        chatLocks.getOrPut(chatJid) { Mutex() }.withLock { block() }

    fun newLocalId(): String = "local_${UUID.randomUUID()}"

    suspend fun send(message: MessageEntity): Result<Unit> {
        require(message.messageId.startsWith("local_"))
        val dao = db.messageDao()
        db.withTransaction { dao.insert(message.copy(status = "sending")) }
        return deliver(message)
    }

    suspend fun retry(localId: String): Result<Unit> {
        if (!localId.startsWith("local_")) return Result.failure(IllegalArgumentException("Invalid local id"))
        val dao = db.messageDao()
        val message = dao.getById(localId)
            ?: return Result.failure(IllegalArgumentException("Message not found"))
        // a second tap while it is going out must not send it twice
        return inOrder(message.chatJid) {
            if (dao.claimRetry(localId) == 0) Result.success(Unit) else deliver(message)
        }
    }

    private suspend fun deliver(message: MessageEntity): Result<Unit> {
        val dao = db.messageDao()
        try {
            val receipt = sender.send(message, message.messageId)
            val viewOnce = ViewOnceKind.fromWireType(message.mediaType) != null
            suspend fun record(keep: Boolean, keptPath: String?) = db.withTransaction {
                val remote = dao.getById(receipt.id)
                // first, because deleting the local row drops the preview still filed under it
                db.linkPreviewDao().move(message.messageId, receipt.id)
                if (remote != null) {
                    dao.deleteById(message.messageId)
                } else {
                    dao.reconcileMessageId(message.messageId, receipt.id, receipt.timestamp)
                }
                if (viewOnce) {
                    if (!keep) dao.clearSentViewOncePayload(receipt.id)
                    else if (keptPath != null) dao.setLocalPath(receipt.id, keptPath)
                }
                receipt.editSource?.let { dao.setEditSource(receipt.id, it) }
                dao.advanceStatus(receipt.id, "sent")
            }
            if (viewOnce) {
                sentViewOnce.handle(message, receipt.id) { keep, path -> record(keep, path) }
                // a kept attachment now lives in its own file
                message.mediaLocalPath?.let { runCatching { File(it).delete() } }
            } else record(keep = false, keptPath = null)
            onSent(message.chatJid, message.quotedId)
            return Result.success(Unit)
        } catch (e: CancellationException) {
            dao.setStatus(message.messageId, "failed")
            throw e
        } catch (e: Exception) {
            dao.setStatus(message.messageId, "failed")
            return Result.failure(e)
        }
    }
}

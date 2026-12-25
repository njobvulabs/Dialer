package com.whatsgo2.app.engine

import com.whatsgo2.app.core.POLL_MESSAGE_TYPE
import com.whatsgo2.app.core.StickerFiles
import com.whatsgo2.app.core.db.LinkPreviewEntity
import com.whatsgo2.app.core.db.MessageEntity
import com.whatsgo2.app.proto.MediaRef
import com.google.protobuf.ByteString
import engine.Client
import engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [editSource] is set for a photo or video, whose caption may be edited later. */
class SendReceipt(val id: String, val timestamp: Long, val editSource: ByteArray? = null)

fun encodeMediaRef(
    mediaType: String, url: String, directPath: String, mediaKey: ByteArray,
    fileEncSha256: ByteArray, fileSha256: ByteArray, fileLength: Long
): ByteArray = MediaRef.newBuilder()
    .setMediaType(mediaType).setUrl(url).setDirectPath(directPath)
    .setMediaKey(ByteString.copyFrom(mediaKey))
    .setFileEncSha256(ByteString.copyFrom(fileEncSha256))
    .setFileSha256(ByteString.copyFrom(fileSha256))
    .setFileLength(fileLength).build().toByteArray()

interface MessageSender {
    suspend fun ownJid(): String
    suspend fun send(message: MessageEntity, localId: String): SendReceipt
    fun cancel(localId: String)
}

class EngineGateway(
    dbPath: String, mediaDir: String, callback: LegacyLoginCallback,
    scope: CoroutineScope, debug: Boolean,
    /** The link preview to send with a text message, by its local id. */
    private val previewFor: suspend (String) -> LinkPreviewEntity? = { null },
    /** Tells the engine what the quoted message was, before a reply to it is sent. */
    private val prepareQuote: suspend (String) -> Unit = {}
) : MessageSender {
    private val sink = ProtoEventSink(callback, scope)
    val client: Client = try {
        Engine.newClient(dbPath, mediaDir, sink, debug)
    } catch (e: Exception) {
        sink.close()
        throw e
    }

    fun close() {
        sink.close()
        client.close()
    }
    override suspend fun ownJid(): String = withContext(Dispatchers.IO) { client.getOwnJID() }

    override suspend fun send(message: MessageEntity, localId: String): SendReceipt = withContext(Dispatchers.IO) {
        val path = message.mediaLocalPath
        message.quotedId?.let { prepareQuote(it) }
        // media replies: the engine attaches the quote to the upload registered under localId
        if (message.mediaType != null && message.mediaType != "text_once" && message.mediaType != POLL_MESSAGE_TYPE && message.quotedId != null) {
            client.setReplyContext(localId, message.quotedId, message.quotedSenderJid ?: "", message.quotedText ?: "")
        }
        val preview = if (message.mediaType == null) previewFor(localId) else null
        val result = when (message.mediaType) {
            null -> if (preview != null) {
                val quoted = message.quotedId != null && message.quotedSenderJid != null
                client.sendTextWithPreview(
                    message.chatJid, message.text,
                    if (quoted) message.quotedId.orEmpty() else "",
                    message.quotedSenderJid.orEmpty(), message.quotedText.orEmpty(), message.mentions.orEmpty(),
                    preview.url, preview.title, preview.description, preview.thumbnail ?: ByteArray(0)
                )
            } else if (!message.mentions.isNullOrBlank()) {
                client.sendTextWithMentions(message.chatJid, message.text, message.quotedId.orEmpty(),
                    message.quotedSenderJid.orEmpty(), message.quotedText.orEmpty(), message.mentions)
            } else if (message.quotedId != null && message.quotedSenderJid != null) {
                client.sendReplyMessage(message.chatJid, message.text, message.quotedId,
                    message.quotedSenderJid, message.quotedText ?: "")
            } else client.sendTextMessage(message.chatJid, message.text)
            POLL_MESSAGE_TYPE -> {
                val quoted = message.quotedId != null && message.quotedSenderJid != null
                client.sendPollMessage(
                    message.chatJid, message.text, message.pollOptions.orEmpty(), message.pollSelectable.toLong(),
                    if (quoted) message.quotedId.orEmpty() else "", message.quotedSenderJid.orEmpty(), message.quotedText.orEmpty()
                )
            }
            "text_once" -> client.sendViewOnceText(
                message.chatJid, requireNotNull(message.mediaCaption), message.quotedId.orEmpty(),
                message.quotedSenderJid.orEmpty(), message.quotedText.orEmpty()
            )
            "image_once", "video_once" -> client.sendViewOnceMedia(
                message.chatJid, requirePath(path), localId, message.mediaType == "video_once"
            )
            "image" -> client.sendImageMessage(message.chatJid, requirePath(path),
                message.mediaCaption ?: "", message.mediaThumbnail ?: ByteArray(0), localId)
            "video" -> client.sendVideoMessage(message.chatJid, requirePath(path),
                message.mediaCaption ?: "", message.mediaThumbnail ?: ByteArray(0), localId)
            "document" -> client.sendDocumentMessage(message.chatJid, requirePath(path),
                message.mediaFileName ?: "document", message.mediaMimetype ?: "",
                message.mediaCaption ?: "", localId)
            "voice_once" -> client.sendViewOnceVoice(
                message.chatJid, requirePath(path), (message.mediaSeconds ?: 0).toLong(),
                message.mediaWaveform ?: ByteArray(0), localId
            )
            "voice", "audio" -> client.sendAudioMessage(message.chatJid, requirePath(path),
                (message.mediaSeconds ?: 0).toLong(), message.mediaType == "voice",
                message.mediaWaveform?.takeIf { message.mediaType == "voice" } ?: ByteArray(0),
                message.mediaMimetype ?: "audio/ogg; codecs=opus", localId)
            "sticker" -> {
                val sticker = requirePath(path)
                val info = StickerFiles.info(sticker)
                val sound = message.stickerAudioPath
                if (sound != null) client.sendSoundSticker(
                    message.chatJid, sticker, requirePath(sound), info.animated,
                    info.width.toLong(), info.height.toLong(), (message.mediaSeconds ?: 0).toLong(), localId
                ) else client.sendStickerMessage(
                    message.chatJid, sticker, info.animated, info.width.toLong(), info.height.toLong(), localId
                )
            }
            else -> error("Unsupported media type: ${message.mediaType}")
        }
        val parts = result.split('|', limit = 3)
        require(parts.size >= 2 && parts[0].isNotBlank()) { "Missing send receipt" }
        val timestamp = parts[1].toLongOrNull() ?: error("Invalid send timestamp")
        SendReceipt(parts[0], timestamp, client.takeSentMedia(parts[0]))
    }

    override fun cancel(localId: String) = client.cancelUpload(localId)

    private fun requirePath(path: String?): String {
        require(path != null && java.io.File(path).isFile) { "File no longer available" }
        return path
    }
}

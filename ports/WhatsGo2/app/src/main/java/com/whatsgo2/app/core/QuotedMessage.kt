package com.whatsgo2.app.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.whatsgo2.app.core.db.MessageEntity
import com.whatsgo2.app.core.db.StatusEntity
import com.whatsgo2.app.data.media.generateImageThumbnail
import com.whatsgo2.app.data.media.generateVideoThumbnail
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val QUOTE_THUMBNAIL_PX = 100
private val QUOTABLE_MEDIA = setOf("image", "video", "voice", "audio", "document", "sticker")

private fun JSONObject.putBytes(name: String, bytes: ByteArray?) = apply {
    if (bytes != null && bytes.isNotEmpty()) put(name, Base64.encodeToString(bytes, Base64.NO_WRAP))
}

/**
 * Describes [message] for the engine, so that a reply quotes its media. A view-once message is
 * described by its kind alone, never its content. Null for text and anything else a reply quotes
 * as words. Reads files: call off the main thread.
 */
fun quotedDescriptor(message: MessageEntity): ByteArray? {
    ViewOnceKind.fromWireType(message.mediaType)?.let { kind ->
        // a message of unknown kind can only be quoted as words
        if (kind == ViewOnceKind.MEDIA) return null
        return JSONObject().put("type", kind.mediaType).put("viewOnce", true).toString().toByteArray()
    }
    val type = message.mediaType?.takeIf { it in QUOTABLE_MEDIA } ?: return null
    val file = message.mediaLocalPath?.takeIf { File(it).isFile }
    // photos sent without a thumbnail, and stickers, get one from the file
    val thumbnail = if (type == "sticker") file?.let(::stickerThumbnail)
    else message.mediaThumbnail?.takeIf { it.isNotEmpty() } ?: file?.let {
        when (type) {
            "image" -> generateImageThumbnail(it, QUOTE_THUMBNAIL_PX)
            "video" -> generateVideoThumbnail(it, QUOTE_THUMBNAIL_PX)
            else -> null
        }
    }
    return JSONObject()
        .put("type", type)
        .put("caption", message.mediaCaption.orEmpty())
        .put("mimetype", message.mediaMimetype ?: defaultMimeType(type))
        .put("fileName", message.mediaFileName.orEmpty())
        .put("seconds", message.mediaSeconds ?: 0)
        .put("animated", message.mediaAnimated)
        .put("url", message.mediaUrl.orEmpty())
        .put("directPath", message.mediaDirectPath.orEmpty())
        .put("fileLength", message.mediaFileLength ?: 0L)
        .putBytes("source", message.editSource)
        .putBytes("waveform", message.mediaWaveform)
        .putBytes("mediaKey", message.mediaKey)
        .putBytes("fileEncSha256", message.mediaFileEncSha256)
        .putBytes("fileSha256", message.mediaFileSha256)
        .putBytes("thumbnail", thumbnail)
        .toString().toByteArray()
}

/** The same for a status being answered. */
fun quotedDescriptor(status: StatusEntity): ByteArray? {
    val type = status.mediaType.lowercase().takeIf { it in QUOTABLE_MEDIA } ?: return null
    return JSONObject()
        .put("type", type)
        .put("caption", status.text)
        .put("mimetype", status.mimetype.ifBlank { defaultMimeType(type) })
        .put("url", status.url)
        .put("directPath", status.directPath)
        .put("fileLength", status.fileLength)
        .putBytes("mediaKey", status.mediaKey)
        .putBytes("fileEncSha256", status.fileEncSHA256)
        .putBytes("fileSha256", status.fileSHA256)
        .putBytes("thumbnail", status.thumbnail)
        .toString().toByteArray()
}

private fun defaultMimeType(type: String) = when (type) {
    "image" -> "image/jpeg"
    "video" -> "video/mp4"
    "voice", "audio" -> "audio/ogg; codecs=opus"
    "sticker" -> "image/webp"
    else -> "application/octet-stream"
}

/** A small PNG of a sticker's first frame, which keeps its transparency. */
private fun stickerThumbnail(path: String): ByteArray? = runCatching {
    val full = BitmapFactory.decodeFile(path) ?: return null
    val scale = QUOTE_THUMBNAIL_PX.toFloat() / max(full.width, full.height)
    val small = if (scale >= 1f) full else Bitmap.createScaledBitmap(
        full, max(1, (full.width * scale).roundToInt()), max(1, (full.height * scale).roundToInt()), true
    )
    ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}.getOrNull()

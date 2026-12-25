package com.whatsgo.app.ui.chat

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.whatsgo.app.ui.chat.models.ChatMessage
import com.whatsgo.app.ui.chat.models.MediaAttachment
import com.whatsgo.app.ui.chat.models.MediaType
import java.io.File

/** Deleted messages that aren't shown, view-once messages and chat notices stay where they are. */
private val ChatMessage.canLeaveChat: Boolean
    get() = !isSystem && !viewOnce && (!isDeleted || showDeletedContent)

/** The text or caption that Copy takes, or null when there is none. */
internal val ChatMessage.copyableText: String?
    get() = text.takeIf { canLeaveChat && it.isNotBlank() }

/** A text, or media that has been downloaded. */
internal val ChatMessage.isShareable: Boolean
    get() = canLeaveChat && (media?.let { it.isDownloaded && it.urlOrPath.isNotBlank() } ?: text.isNotBlank())

/** A voice message, an audio file, or an audio file sent as a document. */
internal val MediaAttachment.isAudio: Boolean
    get() = type == MediaType.VOICE || type == MediaType.AUDIO ||
        (type == MediaType.DOCUMENT && shareMimeType().startsWith("audio/"))

/** A downloaded photo, video or audio. Audio goes to the phone's music. */
internal val ChatMessage.isSavableToGallery: Boolean
    get() = isShareable && media?.let { it.type == MediaType.IMAGE || it.type == MediaType.VIDEO || it.isAudio } == true

/** The type to save [this] under, which also decides the folder it is saved in. */
internal fun MediaAttachment.galleryMimeType(): String {
    val mime = shareMimeType()
    // some senders label Ogg audio "application/ogg", which would be filed with the pictures
    return if (isAudio && !mime.startsWith("audio/")) "audio/ogg" else mime
}

internal fun MediaAttachment.shareMimeType(): String = mimeType?.substringBefore(';')?.trim()?.takeIf { '/' in it }
    ?: when (type) {
        MediaType.IMAGE -> "image/jpeg"
        MediaType.VIDEO -> "video/mp4"
        MediaType.STICKER -> "image/webp"
        MediaType.VOICE, MediaType.AUDIO -> "audio/ogg"
        MediaType.DOCUMENT -> "application/octet-stream"
    }

/** The narrowest type that covers all of [types], which decides the apps offered. */
internal fun commonMimeType(types: List<String>): String {
    val first = types.firstOrNull() ?: return "text/plain"
    if (types.all { it == first }) return first
    val family = first.substringBefore('/')
    return if (types.all { it.substringBefore('/') == family }) "$family/*" else "*/*"
}

private val UnsafeNameCharacters = Regex("""[^\p{L}\p{M}\p{N}._ ()\-]""")

/** A file name safe to create from [name], which a sender chose, or null when nothing is left. */
internal fun safeFileName(name: String?): String? = name?.substringAfterLast('/')
    ?.replace(UnsafeNameCharacters, "_")?.trim(' ', '.')?.takeLast(100)?.takeIf { it.isNotBlank() }

private const val OUTGOING_LIFETIME_MS = 24 * 60 * 60 * 1000L

/**
 * An intent that hands [messages] to another app, with [text] as their words. Files are copied to
 * the share cache under readable names. Reads and writes files: call off the main thread.
 */
internal fun shareIntent(context: Context, messages: List<ChatMessage>, text: String): Intent {
    val outgoing = File(context.cacheDir, "share/outgoing")
    val now = System.currentTimeMillis()
    // the app being shared to may still be reading recent copies, so only old ones are cleared
    outgoing.listFiles()?.filter { now - it.lastModified() > OUTGOING_LIFETIME_MS }?.forEach { it.deleteRecursively() }

    val media = messages.mapNotNull { it.media }
    val uris = media.mapIndexed { index, item ->
        val source = File(item.urlOrPath)
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(item.shareMimeType())
            ?: source.extension.ifBlank { "bin" }
        val name = safeFileName(item.fileName) ?: "${item.type.name.lowercase()}_${index + 1}.$extension"
        // a folder each, so two files with the same name don't collide
        val copy = source.copyTo(File(outgoing, "$now/$index/$name"), overwrite = true)
        FileProvider.getUriForFile(context, "${context.packageName}.whatsgo.fileprovider", copy)
    }
    val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
        .setType(commonMimeType(media.map { it.shareMimeType() }))
    if (text.isNotBlank()) send.putExtra(Intent.EXTRA_TEXT, text)
    if (uris.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    else uris.firstOrNull()?.let { send.putExtra(Intent.EXTRA_STREAM, it) }
    if (uris.isNotEmpty()) send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null)
}

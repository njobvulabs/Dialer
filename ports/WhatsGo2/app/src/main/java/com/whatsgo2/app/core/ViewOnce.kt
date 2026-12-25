package com.whatsgo2.app.core

import com.whatsgo2.app.core.db.MessageEntity
import java.io.File
import java.net.URI

enum class ViewOnceKind(val mediaType: String) {
    PHOTO("image"), VIDEO("video"), TEXT("text"), VOICE("voice"), MEDIA("media");

    val wireType get() = "${mediaType}_once"

    companion object {
        fun fromWireType(type: String?): ViewOnceKind? =
            entries.firstOrNull {
                it.wireType == type?.removeSuffix("_opened")?.removeSuffix("_unavailable")
            }

        fun fromRecoveredMediaType(type: String?): ViewOnceKind? = when (type) {
            "image" -> PHOTO
            "video" -> VIDEO
            "audio", "voice" -> VOICE
            else -> null
        }

        fun isUnavailable(type: String?): Boolean =
            type?.endsWith("_unavailable") == true && fromWireType(type) != null
    }
}

/** A resend may carry the attachment without its original view-once envelope. */
internal fun MessageEntity.protectRecoveredViewOnceMedia(knownViewOnce: Boolean): MessageEntity {
    if (!knownViewOnce) return this
    val kind = ViewOnceKind.fromRecoveredMediaType(mediaType) ?: return this
    return copy(
        mediaType = kind.wireType, text = "", mediaCaption = null,
        mediaThumbnail = null, mediaLocalPath = null, mediaWaveform = null
    )
}

/** Setting: keep view-once messages on this phone and open them any number of times. On unless turned off. */
const val VIEW_ONCE_UNLIMITED_KEY = "view_once_unlimited"

/** Folder, inside the media directory, for attachments kept for unlimited viewing. */
internal const val VIEW_ONCE_SAVED_DIR = "view_once_saved"
internal const val VIEW_ONCE_PARTIAL_SUFFIX = ".part"

internal sealed interface ViewOnceContent {
    /** True when the message stays on this phone: it can be opened again and saved. */
    val saved: Boolean

    data class Text(val value: String, override val saved: Boolean = false) : ViewOnceContent
    data class Media(
        val file: File,
        val kind: ViewOnceKind,
        val mimeType: String,
        override val saved: Boolean = false
    ) : ViewOnceContent

    /** Deletes a one-time copy. A saved attachment is left where it is. */
    fun discard() {
        if (this is Media && !saved) file.delete()
    }
}

/** Erases what a view-once message of this account showed, for when it may be seen only once. */
internal fun MessageEntity.withoutViewOncePayload(): MessageEntity = copy(
    text = "", mediaCaption = null, mediaLocalPath = null, mediaWaveform = null,
    mediaUrl = null, mediaDirectPath = null, mediaKey = null,
    mediaFileEncSha256 = null, mediaFileSha256 = null, mediaFileLength = null
)

internal fun viewOnceMimeType(kind: ViewOnceKind, mimeType: String?): String =
    mimeType?.substringBefore(';')?.trim()?.lowercase()?.takeIf { '/' in it } ?: when (kind) {
        ViewOnceKind.VIDEO -> "video/mp4"
        ViewOnceKind.VOICE -> "audio/ogg"
        else -> "image/jpeg"
    }

internal fun viewOnceFileSuffix(kind: ViewOnceKind, mimeType: String?): String = when (kind) {
    ViewOnceKind.VIDEO -> ".mp4"
    ViewOnceKind.VOICE -> ".ogg"
    else -> when (viewOnceMimeType(kind, mimeType)) {
        "image/png" -> ".png"
        "image/webp" -> ".webp"
        else -> ".jpg"
    }
}

/** Saved files that no message refers to any more. Downloads still in progress are left alone. */
internal fun orphanedViewOnceFiles(files: List<File>, referenced: Set<String>): List<File> =
    files.filter { !it.name.endsWith(VIEW_ONCE_PARTIAL_SUFFIX) && it.path !in referenced }


internal fun viewOnceDownloadPath(directPath: String?, url: String?): String? {
    val path = directPath?.takeIf { it.startsWith("/") && !it.startsWith("//") } ?: run {
        val source = runCatching { URI(url.orEmpty()) }.getOrNull() ?: return null
        val host = source.host?.lowercase() ?: return null
        if (!source.scheme.equals("https", ignoreCase = true) || source.userInfo != null ||
            (host != "whatsapp.net" && !host.endsWith(".whatsapp.net") && !host.endsWith(".fbcdn.net"))
        ) return null
        val rawPath = source.rawPath?.takeIf { it.startsWith("/") && !it.startsWith("//") } ?: return null
        rawPath + (source.rawQuery?.let { "?$it" } ?: "")
    }
    return if ('?' in path) path else "$path?"
}

package com.whatsgo2.app.ui.chat.models

import com.whatsgo2.app.ui.chat.LinkPreview
import com.whatsgo2.app.R
import com.whatsgo2.app.core.PollTally
import com.whatsgo2.app.core.ViewOnceKind

import androidx.annotation.StringRes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class MessageStatus { SENDING, SENT, DELIVERED, READ, FAILED }
/** VOICE is a recorded voice note; AUDIO is a shared audio file. They look and read differently. */
enum class MediaType { IMAGE, VIDEO, VOICE, AUDIO, DOCUMENT, STICKER }

@Immutable
data class MediaAttachment(
    val type: MediaType,
    val urlOrPath: String,
    val fileName: String? = null,
    val durationText: String? = null,
    val isDownloaded: Boolean = false,
    val thumbnail: ByteArray? = null,
    val remoteUrl: String? = null,
    val directPath: String? = null,
    val mediaKey: ByteArray? = null,
    val fileEncSha256: ByteArray? = null,
    val fileSha256: ByteArray? = null,
    val fileLength: Long? = null,
    /** Voice notes only. */
    val waveform: ByteArray? = null,
    val animated: Boolean = false,
    val mimeType: String? = null,
    /** A sticker that plays audio; [soundPath] is set once that audio is on the phone. */
    val hasSound: Boolean = false,
    val soundPath: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MediaAttachment) return false
        return type == other.type &&
                urlOrPath == other.urlOrPath &&
                fileName == other.fileName &&
                durationText == other.durationText &&
                isDownloaded == other.isDownloaded &&
                remoteUrl == other.remoteUrl &&
                directPath == other.directPath &&
                fileLength == other.fileLength &&
                animated == other.animated &&
                mimeType == other.mimeType &&
                hasSound == other.hasSound &&
                soundPath == other.soundPath &&
                thumbnail.contentEquals(other.thumbnail) &&
                waveform.contentEquals(other.waveform) &&
                mediaKey.contentEquals(other.mediaKey) &&
                fileEncSha256.contentEquals(other.fileEncSha256) &&
                fileSha256.contentEquals(other.fileSha256)
    }

    override fun hashCode(): Int {
        var h = type.hashCode()
        h = 31 * h + urlOrPath.hashCode()
        h = 31 * h + isDownloaded.hashCode()
        h = 31 * h + (thumbnail?.contentHashCode() ?: 0)
        return h
    }
}

/** One emoji's reactions on a message. [mine] when this account reacted with it. */
@Immutable
data class ReactionChip(val emoji: String, val count: Int, val mine: Boolean)

/** A sticker someone reacted with. [path] is null until its picture has downloaded. */
@Immutable
data class StickerChip(val reactionId: String, val stickerId: String, val path: String?, val mine: Boolean)

/** Reads the stickerReactions column of a message row. */
internal fun stickerChips(raw: String?): List<StickerChip> =
    raw.orEmpty().split('\u001E').mapNotNull { entry ->
        val parts = entry.split('\u001F')
        if (parts.size != 4) null
        else StickerChip(parts[0], parts[1], parts[2].ifEmpty { null }, parts[3] == "1")
    }

/** Reads the reactions column of a message row: "emoji US fromMe" entries separated by RS. */
internal fun reactionChips(raw: String?): List<ReactionChip> {
    if (raw.isNullOrEmpty()) return emptyList()
    val entries = raw.split('\u001E').mapNotNull { entry ->
        val parts = entry.split('\u001F')
        parts.getOrNull(0)?.takeIf { it.isNotEmpty() }?.let { it to (parts.getOrNull(1) == "1") }
    }
    return entries.groupBy { it.first }
        .map { (emoji, list) -> ReactionChip(emoji, list.size, list.any { it.second }) }
        .sortedByDescending { it.count }
}

/** What the quoted (original) message is. Drives the icon, label and thumbnail of a quote. */
enum class ReplyKind { TEXT, IMAGE, VIDEO, VOICE, AUDIO, DOCUMENT, STICKER, POLL, OTHER }

@Immutable
data class ReplyPreview(
    val senderName: String,
    val text: String,
    val hasMedia: Boolean = false,
    /** Id of the original message, used to jump to it when the quote is tapped. */
    val quotedMessageId: String? = null,
    val kind: ReplyKind = ReplyKind.TEXT,
    val mediaName: String? = null,
    val durationText: String? = null,
    val thumbnail: ByteArray? = null,
    val mediaPath: String? = null,
    /** Set when the original is a view-once message, which shows its own symbol and no content. */
    val viewOnceKind: ViewOnceKind? = null,
    /** Who wrote the original, when it was someone else; picks the colour of the name in the quote. */
    val senderJid: String = "",
    /** When replying to a status, the original status owner's jid so the viewer can be opened. */
    val quotedStatusJid: String? = null,
    /** When replying to a status, true if the original status was posted by this account. */
    val quotedStatusFromMe: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ReplyPreview) return false
        return senderName == other.senderName && senderJid == other.senderJid && text == other.text && hasMedia == other.hasMedia &&
                quotedMessageId == other.quotedMessageId && kind == other.kind &&
                mediaName == other.mediaName && durationText == other.durationText &&
                mediaPath == other.mediaPath && viewOnceKind == other.viewOnceKind &&
                quotedStatusJid == other.quotedStatusJid && quotedStatusFromMe == other.quotedStatusFromMe &&
                thumbnail.contentEquals(other.thumbnail)
    }

    override fun hashCode(): Int {
        var h = senderName.hashCode()
        h = 31 * h + text.hashCode()
        h = 31 * h + (quotedMessageId?.hashCode() ?: 0)
        h = 31 * h + kind.hashCode()
        h = 31 * h + (viewOnceKind?.hashCode() ?: 0)
        h = 31 * h + (quotedStatusJid?.hashCode() ?: 0)
        h = 31 * h + quotedStatusFromMe.hashCode()
        h = 31 * h + (thumbnail?.contentHashCode() ?: 0)
        return h
    }
}

data class ChatMessage(
    val id: Int,
    val messageId: String,
    val senderJid: String,
    val senderName: String = "",
    val text: String,
    val isMine: Boolean,
    val status: MessageStatus = MessageStatus.SENT,
    val replyTo: ReplyPreview? = null,
    val media: MediaAttachment? = null,
    val sendProgress: Int? = null,
    /** Download percent while the media is downloading, null otherwise. */
    val downloadProgress: Int? = null,
    val timestamp: Long = 0L,
    val isEdited: Boolean = false,
    /** The text or caption was sent by this account and may be changed, if still recent enough. */
    val canEdit: Boolean = false,
    /** Reactions grouped by emoji, most used first. */
    val reactions: List<ReactionChip> = emptyList(),
    val stickerReactions: List<StickerChip> = emptyList(),
    val isDeleted: Boolean = false,
    val showDeletedContent: Boolean = false,
    val deletedAt: Long = 0L,
    val isForwarded: Boolean = false,
    val isPinned: Boolean = false,
    /** A notice shown centred in the chat ("Asha added Ben"), not a message anyone wrote. */
    val isSystem: Boolean = false,
    val viewOnceKind: ViewOnceKind? = null,
    val viewOnceOpened: Boolean = false,
    val viewOnceUnavailable: Boolean = false,
    /** A view-once message, sent or received, that can be opened any number of times. */
    val viewOnceUnlimited: Boolean = false,
    /** Its content is already on this phone. */
    val viewOnceSaved: Boolean = false,
    val playedCount: Int = 0,
    val linkPreview: LinkPreview? = null,
    val poll: PollTally? = null
) {
    val viewOnce get() = viewOnceKind != null
    /**
     * Whether to show a view-once message as opened: by a recipient if it is yours, otherwise by
     * you. With unlimited viewing it can still be opened again.
     */
    val viewOnceShownOpened get() = viewOnce && (viewOnceOpened || playedCount > 0)
    /** Tapping it opens the viewer. */
    val viewOnceOpenable get() = viewOnce && !viewOnceOpened &&
        (!isDeleted || (viewOnceUnlimited && showDeletedContent)) &&
        // your own opens once it is sent, and only if its content was kept
        (!isMine || (viewOnceUnlimited && viewOnceSaved &&
            status != MessageStatus.SENDING && status != MessageStatus.FAILED))
}

data class ChatProfile(
    val name: String,
    val avatarLetter: String,
    val statusText: String,
    val isOnline: Boolean,
    val phone: String = "",
    val avatarPath: String? = null
)

enum class MediaOption(@StringRes val labelRes: Int, val icon: ImageVector, val color: Color) {
    GALLERY(R.string.ui_gallery, Icons.Filled.PhotoLibrary, Color(0xFF9C8FFF)),
    CAMERA(R.string.ui_camera, Icons.Filled.CameraAlt, Color(0xFFFF6B8B)),
    STICKER(R.string.ui_sticker, Icons.Filled.EmojiEmotions, Color(0xFF4DD0C8)),
    DOCUMENT(R.string.ui_document, Icons.Filled.Description, Color(0xFF5CA7FF)),
    AUDIO(R.string.ui_audio, Icons.Filled.Headphones, Color(0xFFFF9E66)),
    POLL(R.string.ui_poll, Icons.Filled.Poll, Color(0xFFFFC107)),
    LOCATION(R.string.ui_location, Icons.Filled.Place, Color(0xFF4DD980)),
    CONTACT(R.string.ui_contact, Icons.Filled.Person, Color(0xFFB388FF))
}
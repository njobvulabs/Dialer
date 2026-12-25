package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.core.nameMentions
import com.whatsgo2.app.ui.components.rememberExistingPath

import androidx.compose.ui.platform.LocalContext

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.chat.models.ChatMessage
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.chat.models.ReplyKind
import com.whatsgo2.app.ui.chat.models.ReplyPreview
import java.io.File

/** Icon that goes with each kind of quoted message. TEXT has none. */
internal fun ReplyKind.icon(): ImageVector? = when (this) {
    ReplyKind.TEXT -> null
    ReplyKind.IMAGE -> Icons.Filled.Image
    ReplyKind.VIDEO -> Icons.Filled.Videocam
    ReplyKind.VOICE -> Icons.Filled.Mic
    ReplyKind.AUDIO -> Icons.Filled.Headphones
    ReplyKind.DOCUMENT -> Icons.AutoMirrored.Filled.InsertDriveFile
    ReplyKind.STICKER -> Icons.Filled.EmojiEmotions
    ReplyKind.POLL -> Icons.Filled.Poll
    ReplyKind.OTHER -> Icons.Filled.AttachFile
}

/** The one line shown for a quote: the text itself, or a type label when there is no text. */
@Composable
internal fun ReplyPreview.label(): String = viewOnceKind?.let { stringResource(it.bubbleLabelRes()) } ?: when (kind) {
    ReplyKind.TEXT -> text
    ReplyKind.IMAGE -> text.ifBlank { stringResource(R.string.ui_photo) }
    ReplyKind.VIDEO -> text.ifBlank { stringResource(R.string.ui_video) }
    ReplyKind.VOICE -> stringResource(R.string.ui_voice_message)
    ReplyKind.AUDIO -> mediaName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_audio)
    ReplyKind.DOCUMENT -> mediaName?.takeIf { it.isNotBlank() } ?: text.ifBlank { stringResource(R.string.ui_document) }
    ReplyKind.STICKER -> stringResource(R.string.ui_sticker)
    ReplyKind.POLL -> text.ifBlank { stringResource(R.string.ui_poll) }
    ReplyKind.OTHER -> text.ifBlank { stringResource(R.string.ui_media) }
}

/** Builds the quote shown in the reply bar from the message being replied to. */
internal fun ChatMessage.toReplyPreview(you: String): ReplyPreview {
    val m = media
    val kind = if (poll != null) ReplyKind.POLL else when (m?.type) {
        null -> ReplyKind.TEXT
        MediaType.IMAGE -> ReplyKind.IMAGE
        MediaType.VIDEO -> ReplyKind.VIDEO
        MediaType.VOICE -> ReplyKind.VOICE
        MediaType.AUDIO -> ReplyKind.AUDIO
        MediaType.DOCUMENT -> ReplyKind.DOCUMENT
        MediaType.STICKER -> ReplyKind.STICKER
    }
    return ReplyPreview(
        senderName = if (isMine) you else senderName,
        text = text,
        hasMedia = m != null,
        quotedMessageId = messageId,
        kind = kind,
        mediaName = m?.fileName,
        durationText = m?.durationText,
        thumbnail = m?.thumbnail,
        mediaPath = m?.urlOrPath?.takeIf { it.isNotBlank() },
        viewOnceKind = viewOnceKind
    )
}

/** Icon + one-line label (+ duration for voice / audio). */
@Composable
internal fun QuoteLabel(reply: ReplyPreview, fontSize: TextUnit, iconSize: Dp, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (reply.viewOnceKind != null) {
            CompositionLocalProvider(LocalContentColor provides color) {
                ViewOnceGlyph(opened = false, diameter = iconSize + 2.dp)
            }
            Spacer(Modifier.width(4.dp))
        } else reply.kind.icon()?.let { icon ->
            Icon(icon, null, modifier = Modifier.size(iconSize), tint = color.copy(alpha = 0.75f))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            nameMentions(reply.label(), LocalMentionNames.current),
            fontSize = fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = color,
            modifier = Modifier.weight(1f, fill = false)
        )
        val duration = reply.durationText
        if (duration != null && (reply.kind == ReplyKind.VOICE || reply.kind == ReplyKind.AUDIO)) {
            Text(
                "  $duration",
                fontSize = fontSize,
                maxLines = 1,
                color = color.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * Square preview for photo / video / sticker quotes: the stored thumbnail if there is one, the sticker file,
 * or a tinted tile with the type icon. Videos get a small play badge.
 */
@Composable
internal fun QuoteThumb(reply: ReplyPreview, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    val thumbnail = reply.thumbnail?.takeIf { it.isNotEmpty() }
    val stickerPath = rememberExistingPath(reply.mediaPath?.takeIf { reply.kind == ReplyKind.STICKER })
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            stickerPath != null -> StickerImage(stickerPath, Modifier.fillMaxSize().padding(2.dp))
            thumbnail != null -> coil3.compose.AsyncImage(
                model = thumbnail, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
            )
            else -> reply.kind.icon()?.let {
                Icon(it, null, modifier = Modifier.size(size * 0.5f), tint = tint.copy(alpha = 0.7f))
            }
        }
        if (reply.kind == ReplyKind.VIDEO) {
            Box(
                Modifier.size(size * 0.45f).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(size * 0.3f))
            }
        }
    }
}
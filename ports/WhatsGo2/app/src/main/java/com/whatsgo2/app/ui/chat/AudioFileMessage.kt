package com.whatsgo2.app.ui.chat

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.chat.models.MediaAttachment
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.spatialDefault
import kotlin.math.PI
import kotlin.math.sin

/**
 * Short format name of an audio file ("MP3", "M4A"), from its name when it has a usable extension,
 * otherwise from its MIME type. Null when neither says anything useful.
 */
internal fun audioFormatLabel(fileName: String?, mimeType: String?): String? {
    val extension = fileName?.substringAfterLast('.', "").orEmpty()
    if (extension.length in 2..4 && extension.all(Char::isLetterOrDigit)) return extension.uppercase()
    return when (mimeType?.substringBefore(';')?.trim()?.lowercase()) {
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/mp4", "audio/m4a", "audio/x-m4a" -> "M4A"
        "audio/aac" -> "AAC"
        "audio/ogg", "audio/opus" -> "OGG"
        "audio/wav", "audio/x-wav" -> "WAV"
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/amr" -> "AMR"
        else -> null
    }
}

/**
 * A shared audio file, in the same family as a voice note but easy to tell apart: its name and
 * details sit on a card, and a progress line that turns wavy while playing replaces the waveform.
 *
 * @param playedCount how many people played a sent file; null for a received one.
 * @param time the message time and ticks, shown at the end of the length line.
 */
@Composable
internal fun AudioFileMessage(
    media: MediaAttachment,
    messageId: String,
    contentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    sendStatus: MessageStatus,
    sendProgress: Int?,
    downloadProgress: Int?,
    playedCount: Int? = null,
    time: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val busy = sendStatus == MessageStatus.SENDING || sendStatus == MessageStatus.FAILED
    val canSeek = media.isDownloaded && !busy
    val playback = rememberAudioPlayback(messageId)
    val scrub = remember(messageId) { mutableStateOf<Float?>(null) }

    val details = listOfNotNull(
        audioFormatLabel(media.fileName, media.mimeType),
        media.fileLength?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
    ).joinToString(" · ")

    val played = MaterialTheme.colorScheme.primary
    val remaining = contentColor.copy(alpha = 0.45f)
    val handle = audioAccent(playedCount, played)

    // The wave travels only while this clip plays, and stays flat when animations are off.
    val waving = playback.playing && scrub.value == null && !rememberReducedMotion()
    val amplitude = animateFloatAsState(if (waving) 1f else 0f, spatialDefault(), label = "audio-wave")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(waving) {
        if (!waving) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                phase.floatValue = (phase.floatValue + (now - last) / 1_200_000_000f) % 1f
                last = now
            }
        }
    }
    val wave = remember { Path() }

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Corner.Medium))
                .background(contentColor.copy(alpha = 0.07f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                media.fileName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_audio),
                color = contentColor, style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (details.isNotEmpty()) Text(
                details, color = contentColor.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Top) {
            AudioPlayButton(
                media = media, playing = playback.playing,
                sendStatus = sendStatus, sendProgress = sendProgress, downloadProgress = downloadProgress,
                playLabel = R.string.ui_play_audio, pauseLabel = R.string.ui_pause_audio,
                receiptText = audioReceiptText(playedCount),
                onClick = onClick, onLongClick = onLongClick
            )
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AudioSeekTrack(
                        messageId = messageId, path = media.urlOrPath, canSeek = canSeek,
                        playback = playback, scrub = scrub, onLongClick = onLongClick,
                        modifier = Modifier.weight(1f)
                    ) { fraction, handleWidth ->
                        val stroke = 4.dp.toPx()
                        val middle = size.height / 2f
                        val head = handleWidth / 2f + fraction * (size.width - handleWidth)
                        val gap = handleWidth / 2f + 4.dp.toPx()

                        val playedEnd = head - gap - stroke / 2f
                        val start = stroke / 2f
                        if (playedEnd > start) {
                            val height = 3.dp.toPx() * amplitude.value
                            val length = 24.dp.toPx()
                            fun y(x: Float) =
                                middle + height * sin(2f * PI.toFloat() * (x / length - phase.floatValue))
                            wave.reset()
                            wave.moveTo(start, y(start))
                            var x = start
                            while (x < playedEnd) {
                                x = (x + 2.dp.toPx()).coerceAtMost(playedEnd)
                                wave.lineTo(x, y(x))
                            }
                            drawPath(wave, played, style = Stroke(stroke, cap = StrokeCap.Round))
                        }

                        val restStart = head + gap
                        if (restStart < size.width) {
                            drawRoundRect(
                                remaining, Offset(restStart, middle - stroke / 2f),
                                Size(size.width - restStart, stroke), CornerRadius(stroke / 2f)
                            )
                            // stop dot marking the end of the track
                            drawCircle(played, stroke / 2f, Offset(size.width - stroke / 2f, middle))
                        }

                        val handleHeight = 22.dp.toPx()
                        drawRoundRect(
                            handle, Offset(head - handleWidth / 2f, middle - handleHeight / 2f),
                            Size(handleWidth, handleHeight), CornerRadius(handleWidth / 2f)
                        )
                    }
                    AudioTrailingSlot(
                        showSpeed = playback.active && canSeek, speed = playback.speed,
                        icon = Icons.Filled.MusicNote, iconLabel = stringResource(R.string.ui_audio),
                        iconTint = audioAccent(playedCount, contentColor), contentColor = contentColor
                    )
                }
                AudioStatusLine(
                    media = media, playback = playback, scrub = scrub.value,
                    sendStatus = sendStatus, sendProgress = sendProgress,
                    contentColor = contentColor, time = time, downloadProgress = downloadProgress,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

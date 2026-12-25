package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.chat.models.MediaAttachment
import com.whatsgo2.app.ui.chat.models.MessageStatus

private const val VOICE_BARS = 32

/** The recorded peaks (0..100) reduced to [VOICE_BARS] heights; a fixed pattern when there are none. */
internal fun voiceBars(waveform: ByteArray?): List<Float> {
    if (waveform == null || waveform.isEmpty()) {
        return List(VOICE_BARS) { 0.3f + 0.7f * ((it * 7) % 10) / 10f }
    }
    return List(VOICE_BARS) { index ->
        val from = index * waveform.size / VOICE_BARS
        val to = ((index + 1) * waveform.size / VOICE_BARS)
            .coerceAtLeast(from + 1)
            .coerceAtMost(waveform.size)
        ((from until to).maxOfOrNull { waveform[it].toInt() }?.div(100f) ?: 0.1f).coerceIn(0.1f, 1f)
    }
}

/**
 * A recorded voice note: the play button, a waveform that fills as it plays and doubles as the
 * seek bar, and the length with the message time underneath. Playback only redraws the waveform.
 *
 * @param playedCount how many people played a sent note; null for a received one.
 * @param playedByMe you played this received note: it shows the played colour, as a sent one does.
 * @param time the message time and ticks, shown at the end of the length line.
 */
@Composable
internal fun VoiceMessagePlayer(
    media: MediaAttachment,
    messageId: String,
    contentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    sendStatus: MessageStatus,
    sendProgress: Int?,
    downloadProgress: Int?,
    playedCount: Int? = null,
    playedByMe: Boolean = false,
    time: (@Composable () -> Unit)? = null
) {
    val busy = sendStatus == MessageStatus.SENDING || sendStatus == MessageStatus.FAILED
    val canSeek = media.isDownloaded && !busy
    val playback = rememberAudioPlayback(messageId)
    val scrub = remember(messageId) { mutableStateOf<Float?>(null) }
    val bars = remember(media.waveform) { voiceBars(media.waveform) }

    val played = MaterialTheme.colorScheme.primary
    val unplayed = contentColor.copy(alpha = 0.45f)
    val handle = audioAccent(if (playedByMe) 1 else playedCount, played)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AudioPlayButton(
            media = media, playing = playback.playing,
            sendStatus = sendStatus, sendProgress = sendProgress, downloadProgress = downloadProgress,
            playLabel = R.string.ui_play_voice_message, pauseLabel = R.string.ui_pause_voice_message,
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
                    val step = size.width / bars.size
                    val barWidth = step * 0.58f
                    val handleHeight = 36.dp.toPx()
                    val head = handleWidth / 2f + fraction * (size.width - handleWidth)
                    // bars leave a small gap around the handle
                    val clearance = handleWidth / 2f + 2.dp.toPx()
                    bars.forEachIndexed { i, level ->
                        val centre = (i + 0.5f) * step
                        if (kotlin.math.abs(centre - head) < clearance + barWidth / 2f) return@forEachIndexed
                        val height = (32.dp.toPx() * level).coerceAtLeast(barWidth)
                        drawRoundRect(
                            color = if (centre < head) played else unplayed,
                            topLeft = Offset(centre - barWidth / 2f, (size.height - height) / 2f),
                            size = Size(barWidth, height),
                            cornerRadius = CornerRadius(barWidth / 2f)
                        )
                    }
                    drawRoundRect(
                        color = handle,
                        topLeft = Offset(head - handleWidth / 2f, (size.height - handleHeight) / 2f),
                        size = Size(handleWidth, handleHeight),
                        cornerRadius = CornerRadius(handleWidth / 2f)
                    )
                }
                AudioTrailingSlot(
                    showSpeed = playback.active && canSeek, speed = playback.speed,
                    icon = Icons.Filled.Mic, iconLabel = stringResource(R.string.ui_voice_message),
                    iconTint = audioAccent(if (playedByMe) 1 else playedCount, contentColor), contentColor = contentColor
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

package com.whatsgo2.app.ui.chat

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.transferLabel
import com.whatsgo2.app.ui.chat.models.MediaAttachment
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.extraColors
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.flow.collectLatest

/*
 * The parts a voice note and an audio file bubble share: play button, seek track,
 * speed / receipt slot and the duration line with the message time.
 */

internal val AUDIO_BUTTON_SIZE = 52.dp

/** What one audio bubble needs from the shared player. Only the clip being played changes. */
@Stable
internal class AudioPlayback(
    active: State<Boolean>,
    playing: State<Boolean>,
    positionSeconds: State<Int>,
    durationMs: State<Int>,
    speed: State<Float>,
    progress: State<Float>
) {
    val active by active
    val playing by playing
    /** -1 when this clip isn't the active one. */
    val positionSeconds by positionSeconds
    val durationMs by durationMs
    val speed by speed
    /** 0..1, smoothed between the player's ticks. Read it while drawing, not while composing. */
    val progress by progress
}

@Composable
internal fun rememberAudioPlayback(messageId: String): AudioPlayback {
    val state = LocalVoicePlayer.current.state.collectAsStateWithLifecycle()
    val active = remember(messageId) { derivedStateOf { state.value.messageId == messageId } }
    val playing = remember(messageId) { derivedStateOf { active.value && state.value.playing } }
    val seconds = remember(messageId) {
        derivedStateOf { if (active.value) state.value.positionMs / 1000 else -1 }
    }
    val duration = remember(messageId) { derivedStateOf { if (active.value) state.value.durationMs else 0 } }
    val speed = remember { derivedStateOf { state.value.speed } }
    val target = remember(messageId) {
        derivedStateOf {
            val now = state.value
            if (active.value && now.durationMs > 0) (now.positionMs / now.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
        }
    }
    // Linear tween between the 100 ms ticks so the playhead glides instead of stepping. Driven from
    // an effect, so a tick doesn't recompose the bubble.
    val animatable = remember(messageId) { Animatable(Snapshot.withoutReadObservation { target.value }) }
    LaunchedEffect(animatable) {
        snapshotFlow { target.value }.collectLatest { animatable.animateTo(it, tween(120, easing = LinearEasing)) }
    }
    val progress = animatable.asState()
    return remember(messageId, progress) { AudioPlayback(active, playing, seconds, duration, speed, progress) }
}

/** "Played by 2 people" / "No play reported" for a sent clip, null for a received one. */
@Composable
internal fun audioReceiptText(playedCount: Int?): String? = playedCount?.let { count ->
    if (count > 0) pluralStringResource(R.plurals.audio_played_count, count, count)
    else stringResource(R.string.audio_not_played)
}

/** The accent of the seek handle and receipt icon: the "played" blue once someone has played it. */
@Composable
internal fun audioAccent(playedCount: Int?, otherwise: Color): Color =
    if ((playedCount ?: 0) > 0) MaterialTheme.extraColors.playedReceipt else otherwise

/**
 * Play / pause / download / cancel / retry. A circle at rest that morphs into a squircle while
 * playing and tightens further while pressed.
 */
@Composable
internal fun AudioPlayButton(
    media: MediaAttachment,
    playing: Boolean,
    sendStatus: MessageStatus,
    sendProgress: Int?,
    downloadProgress: Int?,
    playLabel: Int,
    pauseLabel: Int,
    receiptText: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val failed = sendStatus == MessageStatus.FAILED
    val busy = failed || sendStatus == MessageStatus.SENDING
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed) 12.dp else if (playing) 18.dp else AUDIO_BUTTON_SIZE / 2,
        spatialFast(), label = "audio-button-corner"
    )
    val container = if (failed) cs.errorContainer else cs.primary
    val content = if (failed) cs.onErrorContainer else cs.onPrimary
    val label = stringResource(
        when {
            failed -> R.string.ui_retry
            busy -> R.string.ui_cancel
            downloadProgress != null -> R.string.ui_cancel_download
            !media.isDownloaded -> R.string.ui_download
            playing -> pauseLabel
            else -> playLabel
        }
    )
    val state = downloadProgress?.let { stringResource(R.string.ui_downloading_x_percent, it) } ?: receiptText
    Box(
        Modifier
            .size(AUDIO_BUTTON_SIZE)
            // the spring can overshoot below zero
            .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(container)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
            }
            .combinedClickable(
                interactionSource = interaction, indication = LocalIndication.current,
                role = Role.Button, onClick = onClick, onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // the button names the action itself, so the icons and rings stay silent
        Box(Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            when {
                busy -> InlineUploadRing(sendStatus, sendProgress, content, 34.dp)
                downloadProgress != null -> DownloadRing(downloadProgress, content, 36.dp)
                else -> AnimatedContent(
                    targetState = when {
                        !media.isDownloaded -> Icons.Filled.Download
                        playing -> Icons.Filled.Pause
                        else -> Icons.Filled.PlayArrow
                    },
                    transitionSpec = {
                        (scaleIn(spatialFast(), initialScale = 0.5f) + fadeIn(effectsDefault())) togetherWith
                                (scaleOut(effectsFast(), targetScale = 0.5f) + fadeOut(effectsFast()))
                    },
                    label = "audio-button-icon"
                ) { icon -> Icon(icon, null, tint = content, modifier = Modifier.size(30.dp)) }
            }
        }
    }
}

/**
 * The seek surface: tap to jump, drag to scrub, or set the position from a screen reader.
 * [draw] paints the track with the current fraction and the handle's width, which narrows while
 * dragged. Time runs left to right in every layout direction, as media progress should.
 */
@Composable
internal fun AudioSeekTrack(
    messageId: String,
    path: String,
    canSeek: Boolean,
    playback: AudioPlayback,
    scrub: MutableState<Float?>,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    draw: DrawScope.(fraction: Float, handleWidth: Float) -> Unit
) {
    val player = LocalVoicePlayer.current
    val haptic = LocalHapticFeedback.current
    val longClick by rememberUpdatedState(onLongClick)
    val label = stringResource(R.string.ui_audio_position)
    val percent by remember(playback) { derivedStateOf { (playback.progress * 100).toInt() } }
    val handle by animateDpAsState(if (scrub.value != null) 2.dp else 4.dp, spatialFast(), label = "audio-handle")
    val seekSemantics = if (canSeek) {
        val position = scrub.value ?: (percent / 100f)
        Modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
            setProgress { target ->
                player.seekOrPlayFrom(messageId, path, target)
                true
            }
        }
    } else Modifier

    Canvas(
        modifier
            .height(AUDIO_BUTTON_SIZE)
            .then(seekSemantics)
            .padding(horizontal = 6.dp)
            .pointerInput(canSeek, messageId, path) {
                if (!canSeek) return@pointerInput
                detectTapGestures(
                    onLongPress = { longClick() },
                    onTap = { at ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        player.seekOrPlayFrom(messageId, path, (at.x / size.width).coerceIn(0f, 1f))
                    }
                )
            }
            .pointerInput(canSeek, messageId, path) {
                if (!canSeek) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scrub.value = (it.x / size.width).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        scrub.value = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        scrub.value?.let { player.seekOrPlayFrom(messageId, path, it) }
                        scrub.value = null
                    },
                    onDragCancel = { scrub.value = null }
                )
            }
    ) {
        draw(scrub.value ?: playback.progress, handle.toPx().coerceIn(0f, size.width))
    }
}

/**
 * The 48 dp slot after the track. At rest it shows what kind of clip this is (tinted once played);
 * for the active clip it is the speed button. The slot keeps its size, so the track never jumps.
 */
@Composable
internal fun AudioTrailingSlot(
    showSpeed: Boolean,
    speed: Float,
    icon: ImageVector,
    iconLabel: String,
    iconTint: Color,
    contentColor: Color
) {
    val player = LocalVoicePlayer.current
    val haptic = LocalHapticFeedback.current
    val changeSpeed = stringResource(R.string.audio_change_speed)
    AnimatedContent(
        targetState = showSpeed,
        transitionSpec = {
            (scaleIn(spatialFast(), initialScale = 0.6f) + fadeIn(effectsDefault())) togetherWith
                    (scaleOut(effectsFast(), targetScale = 0.6f) + fadeOut(effectsFast()))
        },
        contentAlignment = Alignment.Center,
        label = "audio-slot"
    ) { speedShown ->
        if (speedShown) {
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val corner by animateDpAsState(if (pressed) 8.dp else 20.dp, spatialFast(), label = "speed-corner")
            Box(
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        interactionSource = interaction, indication = LocalIndication.current, role = Role.Button,
                        onClickLabel = changeSpeed,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            player.cycleSpeed()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
                Box(
                    Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 32.dp)
                        .clip(shape)
                        .background(contentColor.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val whole = speed == speed.toInt().toFloat()
                    AnimatedContent(
                        targetState = if (whole) "${speed.toInt()}x" else "${speed}x",
                        transitionSpec = {
                            (slideInVertically(spatialFast()) { it } + fadeIn(effectsDefault())) togetherWith
                                    (slideOutVertically(effectsFast()) { -it } + fadeOut(effectsFast()))
                        },
                        label = "audio-speed"
                    ) { text ->
                        Text(
                            text, color = contentColor, style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                }
            }
        } else {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(contentColor.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, iconLabel, tint = iconTint, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * The line under the track: position or length (or what the transfer is doing) with the message
 * [time] at its end. At large font sizes the time drops to its own line.
 */
@Composable
internal fun AudioStatusLine(
    media: MediaAttachment,
    playback: AudioPlayback,
    scrub: Float?,
    sendStatus: MessageStatus,
    sendProgress: Int?,
    contentColor: Color,
    time: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    downloadProgress: Int? = null
) {
    val context = LocalContext.current
    val total = media.durationText?.takeIf { it != "0:00" }
    val failed = sendStatus == MessageStatus.FAILED
    val position = when {
        scrub != null && playback.durationMs > 0 -> formatClock((scrub * playback.durationMs / 1000).toInt())
        playback.positionSeconds >= 0 -> formatClock(playback.positionSeconds)
        else -> null
    }
    val text = when {
        failed -> stringResource(R.string.ui_failed_tap_to_retry)
        sendStatus == MessageStatus.SENDING && (sendProgress ?: 0) > 0 ->
            listOfNotNull(
                stringResource(R.string.ui_sending_progress, sendProgress ?: 0),
                transferLabel(context, sendProgress ?: 0, media.fileLength ?: 0L)
            ).joinToString(" · ")
        sendStatus == MessageStatus.SENDING -> stringResource(R.string.ui_sending)
        !media.isDownloaded && downloadProgress != null &&
            transferLabel(context, downloadProgress, media.fileLength ?: 0L) != null ->
            transferLabel(context, downloadProgress, media.fileLength ?: 0L).orEmpty()
        position != null -> listOfNotNull(position, total).joinToString(" / ")
        !media.isDownloaded -> listOfNotNull(
            total, media.fileLength?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
        ).joinToString(" · ")
        else -> total.orEmpty()
    }
    InlineFooter(modifier = modifier.fillMaxWidth(), footer = { Box { time?.invoke() } }) {
        Text(
            text,
            color = if (failed) MaterialTheme.colorScheme.error else contentColor.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

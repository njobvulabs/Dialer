package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.PlaybackSource
import com.whatsgo2.app.data.media.VoicePlayer
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast

/**
 * What is playing from a chat other than [exceptChat]: null when nothing is, when it is paused, or
 * when it belongs to the chat on screen, whose own message already has the controls. A paused
 * voice note or audio file leaves the card, and it comes back when it plays again.
 */
@Composable
internal fun rememberNowPlaying(player: VoicePlayer, exceptChat: String? = null): PlaybackSource? {
    val state = player.state.collectAsStateWithLifecycle()
    val source by remember(player, exceptChat) {
        derivedStateOf { state.value.source?.takeIf { it.chatJid != exceptChat && state.value.playing } }
    }
    return source
}

/**
 * A card above the top bar for a voice note or audio file that is playing: pause, close, or tap
 * to go back to its chat. Rounded rectangles, so that they are told apart from the call pill, and
 * each kind has its own: a voice note shows its waveform, an audio file its name on a music tile.
 * [modifier] applies only while the card is there.
 */
@Composable
internal fun NowPlayingBar(
    source: PlaybackSource?,
    player: VoicePlayer,
    onOpen: (PlaybackSource) -> Unit,
    modifier: Modifier = Modifier
) {
    // kept while the card leaves
    var last by remember { mutableStateOf(source) }
    if (source != null) last = source
    AnimatedVisibility(
        visible = source != null,
        enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
        exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
    ) {
        last?.let { shown ->
            Box(modifier) {
                if (shown.isVoiceNote) VoiceNoteCard(shown, player, onOpen) else AudioFileCard(shown, player, onOpen)
            }
        }
    }
}

/** What both cards read from the player. Only [fraction] changes between seconds: read it while drawing. */
private class NowPlaying(
    playing: State<Boolean>, position: State<Int>, length: State<Int>, val fraction: () -> Float
) {
    val playing by playing
    val positionSeconds by position
    val lengthSeconds by length
    val time get() = "${formatClock(positionSeconds)} / ${formatClock(lengthSeconds)}"
}

@Composable
private fun rememberNowPlayingState(player: VoicePlayer): NowPlaying {
    val state = player.state.collectAsStateWithLifecycle()
    return remember(state) {
        NowPlaying(
            playing = derivedStateOf { state.value.playing },
            position = derivedStateOf { state.value.positionMs / 1000 },
            length = derivedStateOf { state.value.durationMs / 1000 },
            fraction = {
                val now = state.value
                if (now.durationMs > 0) (now.positionMs / now.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            }
        )
    }
}

private fun PlaybackSource.title() =
    if (chatName.isBlank() || chatName == sender) sender else "$sender · $chatName"

@Composable
private fun CardFrame(
    source: PlaybackSource,
    container: Color,
    content: Color,
    onOpen: (PlaybackSource) -> Unit,
    inside: @Composable ColumnScope.() -> Unit
) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(Corner.Large),
        color = container,
        contentColor = content
    ) {
        Column(
            Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.ui_now_playing_open)) { onOpen(source) },
            content = inside
        )
    }
}

/** Mint-toned like your voice notes: play, who and where, and the waveform filling as it plays. */
@Composable
private fun VoiceNoteCard(source: PlaybackSource, player: VoicePlayer, onOpen: (PlaybackSource) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val now = rememberNowPlayingState(player)
    val bars = remember(source) { voiceBars(source.waveform) }
    CardFrame(source, cs.secondaryContainer, cs.onSecondaryContainer, onOpen) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayPause(player, now.playing, cs.primary, cs.onPrimary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Mic, stringResource(R.string.ui_voice_message), Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        source.title(), style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(now.time, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), maxLines = 1)
                }
                val played = cs.primary
                val unplayed = cs.onSecondaryContainer.copy(alpha = 0.35f)
                // time runs left to right in every layout direction, as media progress does
                Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                    val step = size.width / bars.size
                    val width = step * 0.55f
                    val head = now.fraction() * size.width
                    bars.forEachIndexed { i, level ->
                        val centre = (i + 0.5f) * step
                        val height = (size.height * level).coerceAtLeast(width)
                        drawRoundRect(
                            color = if (centre <= head) played else unplayed,
                            topLeft = Offset(centre - width / 2f, (size.height - height) / 2f),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(width / 2f)
                        )
                    }
                }
            }
            CloseButton(player)
        }
    }
}

/** A music tile, the file's name, who sent it, and a straight progress line along the bottom. */
@Composable
private fun AudioFileCard(source: PlaybackSource, player: VoicePlayer, onOpen: (PlaybackSource) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val now = rememberNowPlayingState(player)
    CardFrame(source, cs.tertiaryContainer, cs.onTertiaryContainer, onOpen) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(Corner.Medium)).background(cs.tertiary),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.MusicNote, null, tint = cs.onTertiary) }
            Column(Modifier.weight(1f)) {
                Text(
                    source.fileName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_audio),
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    source.title(), style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(now.time, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
            }
            PlayPause(player, now.playing, cs.tertiary, cs.onTertiary)
            CloseButton(player)
        }
        LinearProgressIndicator(
            progress = now.fraction,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            color = cs.tertiary,
            trackColor = cs.onTertiaryContainer.copy(alpha = 0.2f)
        )
    }
}

/** Round while paused, a squircle while playing, tighter while pressed. */
@Composable
private fun PlayPause(player: VoicePlayer, playing: Boolean, container: Color, content: Color) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(
        when { pressed -> 8.dp; playing -> Corner.Medium; else -> 24.dp },
        spatialFast(), label = "now-playing-corner"
    )
    FilledIconButton(
        onClick = { if (playing) player.pause() else player.resume() },
        interactionSource = press,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = content),
        modifier = Modifier.minimumInteractiveComponentSize().size(44.dp)
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (scaleIn(spatialFast(), initialScale = 0.5f) + fadeIn(effectsDefault())) togetherWith
                    (scaleOut(effectsFast(), targetScale = 0.5f) + fadeOut(effectsFast()))
            },
            label = "now-playing-icon"
        ) { isPlaying ->
            Icon(
                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                stringResource(if (isPlaying) R.string.ui_pause else R.string.ui_play)
            )
        }
    }
}

@Composable
private fun CloseButton(player: VoicePlayer) {
    IconButton(onClick = player::stop) { Icon(Icons.Filled.Close, stringResource(R.string.ui_close)) }
}

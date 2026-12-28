package com.whatsgo2.app.ui.chat

import android.net.Uri
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.ChoiceOption
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.delay

@Composable
internal fun rememberAttachmentPlayer(): ExoPlayer {
    val context = LocalContext.current
    val player = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    return player
}

internal fun ExoPlayer.preview(uri: Uri, autoplay: Boolean) {
    val item = MediaItem.Builder().setUri(uri).setMediaId(uri.toString()).build()
    setMediaItem(item)
    playWhenReady = autoplay
    prepare()
}

internal fun ExoPlayer.togglePreview() {
    if (playWhenReady && playbackState != Player.STATE_ENDED && playerError == null) pause()
    else {
        if (playerError != null) prepare()
        if (playbackState == Player.STATE_ENDED) seekTo(0)
        play()
    }
}

@Composable
internal fun attachmentPlaying(player: ExoPlayer): Boolean {
    var playing by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        fun update() {
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE && player.playerError == null
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = update()
        }
        player.addListener(listener)
        update()
        onDispose { player.removeListener(listener) }
    }
    return playing
}

@Composable
internal fun AttachmentPlayButton(playing: Boolean, name: String = "", onClick: () -> Unit) {
    val action = stringResource(if (playing) R.string.attachment_pause_preview else R.string.attachment_play_preview)
    val description = if (name.isBlank()) action else stringResource(R.string.attachment_preview_action_item, action, name)
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            description
        )
    }
}

@Composable
internal fun AttachmentPlaybackControls(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    seekable: Boolean = true,
    @StringRes errorLabel: Int = R.string.attachment_preview_failed
) {
    val playing = attachmentPlaying(player)
    var duration by remember(player) { mutableLongStateOf(0L) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var seek by remember(player) { mutableStateOf<Float?>(null) }
    var error by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(playerError: PlaybackException) { error = true }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) error = false
            }
        }
        player.addListener(listener)
        error = player.playerError != null
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        while (true) {
            duration = player.duration.coerceAtLeast(0L)
            position = player.currentPosition.coerceAtLeast(0L)
            delay(150)
        }
    }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AttachmentPlayButton(playing) {
                if (seekable || player.playbackState != Player.STATE_ENDED) player.togglePreview()
            }
            val progress = if (duration == 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f)
            if (seekable) {
                Slider(
                    value = seek ?: progress,
                    onValueChange = { seek = it },
                    onValueChangeFinished = {
                        seek?.let { player.seekTo((it * duration).toLong()) }
                        seek = null
                    },
                    enabled = duration > 0L,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
            }
            val elapsed = DateUtils.formatElapsedTime(position / 1000)
            Text(
                if (duration > 0L) "$elapsed / ${DateUtils.formatElapsedTime(duration / 1000)}" else elapsed,
                style = MaterialTheme.typography.labelMedium
            )
        }
        if (error) Text(stringResource(errorLabel), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun AudioAttachmentSheet(
    pending: PendingAudio,
    onDismiss: () -> Unit,
    onVoice: (Boolean, Long, Long) -> Unit,
    onCancelConversion: () -> Unit,
    onFile: (Long, Long) -> Unit,
    allowViewOnce: Boolean = true
) {
    AppBottomSheet(onDismiss = onDismiss) {
        val player = rememberAttachmentPlayer()
        LaunchedEffect(pending.file.localPath) { player.preview(Uri.fromFile(File(pending.file.localPath)), false) }
        LaunchedEffect(pending.converting) { if (pending.converting) player.pause() }
        var choice by rememberSaveable(pending.file.localPath) { mutableIntStateOf(0) }
        var viewOnce by rememberSaveable(pending.file.localPath) { mutableStateOf(false) }
        val durationMs = pending.file.duration * 1000L
        var showTrim by rememberSaveable(pending.file.localPath) { mutableStateOf(false) }
        var trimStart by rememberSaveable(pending.file.localPath) { mutableStateOf(0L) }
        var trimEnd by rememberSaveable(pending.file.localPath) { mutableStateOf(durationMs) }
        var playhead by remember { mutableStateOf(0L) }
        val trimmed = trimStart > 0L || trimEnd < durationMs
        val keptSeconds = if (trimmed) ((trimEnd - trimStart) + 999) / 1000 else pending.file.duration.toLong()
        LaunchedEffect(player, showTrim, trimStart, trimEnd) {
            while (true) {
                playhead = player.currentPosition
                if (showTrim && player.isPlaying && playhead >= trimEnd) {
                    player.pause()
                    player.seekTo(trimStart)
                }
                delay(100)
            }
        }
        val voiceAvailable = keptSeconds <= 300
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ui_send_audio), style = MaterialTheme.typography.headlineSmall)
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Icon(Icons.Filled.MusicNote, null, Modifier.padding(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(pending.file.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            val details = listOfNotNull(
                                pending.file.duration.takeIf { it > 0 }?.let { DateUtils.formatElapsedTime(it.toLong()) },
                                audioFormatLabel(pending.file.fileName, pending.file.mimeType)
                            ).joinToString(" · ")
                            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!pending.converting && durationMs > MIN_TRIM_MS * 2) {
                            FilledTonalIconToggleButton(checked = showTrim, onCheckedChange = { showTrim = it }) {
                                Icon(Icons.Filled.ContentCut, stringResource(R.string.audio_trim_open))
                            }
                        }
                    }
                    if (!pending.converting && showTrim && durationMs > 0L) {
                        Spacer(Modifier.height(12.dp))
                        AudioTrimmer(
                            path = pending.file.localPath,
                            durationMs = durationMs,
                            startMs = trimStart,
                            endMs = trimEnd,
                            positionMs = playhead,
                            onChange = { s, e ->
                                val startMoved = s != trimStart
                                trimStart = s
                                trimEnd = e
                                if (startMoved) player.seekTo(s) else if (player.currentPosition > e) player.seekTo(s)
                            }
                        )
                    }
                    if (!pending.converting) {
                        // space between the file's name and the player, so the icon tile and play button never touch
                        Spacer(Modifier.height(12.dp))
                        AttachmentPlaybackControls(player)
                    }
                }
            }
            if (pending.converting) {
                AttachmentProcessingProgress(stringResource(R.string.ui_converting), pending.progress)
                TextButton(onClick = onCancelConversion) { Text(stringResource(R.string.ui_cancel)) }
            } else {
                if (voiceAvailable) {
                    val showChoiceIcons = LocalDensity.current.fontScale <= 1.15f
                    ConnectedChoiceRow(
                        listOf(
                            ChoiceOption(stringResource(R.string.ui_audio_file), Icons.Filled.AudioFile.takeIf { showChoiceIcons }),
                            ChoiceOption(stringResource(R.string.ui_voice_note), Icons.Filled.Mic.takeIf { showChoiceIcons })
                        ),
                        selectedIndex = choice, onSelect = { choice = it }
                    )
                } else {
                    Text(stringResource(R.string.ui_too_long_for_voice_note_audio),
                        style = MaterialTheme.typography.bodyMedium)
                }
                val sendingVoice = choice == 1 && voiceAvailable
                Text(
                    stringResource(
                        when {
                            sendingVoice && viewOnce -> R.string.attachment_view_once_hint
                            sendingVoice -> R.string.attachment_send_as_voice_body
                            else -> R.string.attachment_send_as_file_body
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (sendingVoice && allowViewOnce) ViewOnceToggle(viewOnce) { viewOnce = it }
                    Button(
                        onClick = {
                            val s = if (trimmed) trimStart else 0L
                            val e = if (trimmed) trimEnd else 0L
                            if (sendingVoice) onVoice(viewOnce, s, e) else onFile(s, e)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    ) { Text(stringResource(R.string.attachment_send)) }
                }
            }
        }
    }
}

@Composable
internal fun AttachmentProcessingProgress(label: String, progress: Float?, modifier: Modifier = Modifier) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
    val formatter = remember(locale) { NumberFormat.getPercentInstance(locale ?: java.util.Locale.getDefault()) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (progress != null) {
                Text(formatter.format(progress.coerceIn(0f, 1f).toDouble()), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    }
}

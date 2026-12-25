package com.whatsgo2.app.ui.chat

import android.net.Uri
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.BuiltSticker
import com.whatsgo2.app.data.media.CropFrame
import com.whatsgo2.app.data.media.EDITED_STICKER_CLIP_LIMIT_MS
import com.whatsgo2.app.data.media.MediaClip
import com.whatsgo2.app.data.media.STICKER_CLIP_LIMIT_MS
import com.whatsgo2.app.data.media.STICKER_FPS_RANGE
import com.whatsgo2.app.data.media.SoundSource
import com.whatsgo2.app.data.media.StickerKind
import com.whatsgo2.app.data.media.StickerLook
import com.whatsgo2.app.data.media.StickerShape
import com.whatsgo2.app.data.media.StickerSource
import com.whatsgo2.app.data.media.StickerTags
import com.whatsgo2.app.data.media.StickerText
import com.whatsgo2.app.data.media.StickerTooLargeException
import com.whatsgo2.app.data.media.buildSticker
import com.whatsgo2.app.data.media.buildStickerSound
import com.whatsgo2.app.data.media.copyStickerSound
import com.whatsgo2.app.data.media.fitClip
import com.whatsgo2.app.data.media.inspectSoundSource
import com.whatsgo2.app.data.media.inspectStickerSource
import com.whatsgo2.app.data.media.mirroredCrop
import com.whatsgo2.app.data.media.turnedCrop
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SoundChoice { NONE, ORIGINAL, VIDEO, FILE }

/** A built sticker waiting to be sent. */
internal data class StickerResult(val sticker: BuiltSticker, val sound: File?, val soundSeconds: Int) {
    fun delete() {
        sticker.file.delete()
        sound?.delete()
    }
}

/**
 * The sticker being made. Held outside the composition so that rotation keeps it.
 * When [editing] an existing sticker, [originalSoundPath] is the sound it came with.
 */
@Stable
internal class StickerMakerState(
    val uri: String,
    val originalSoundPath: String? = null,
    val editing: Boolean = false
) {
    var source by mutableStateOf<StickerSource?>(null)
        private set
    var crop by mutableStateOf(CropFrame())
    var mirrored by mutableStateOf(false)
        private set
    var quarterTurns by mutableIntStateOf(0)
        private set
    var shape by mutableStateOf(StickerShape.ORIGINAL)
    var border by mutableStateOf(false)
    var texts by mutableStateOf(emptyList<StickerText>())
        private set
    var selectedText by mutableIntStateOf(-1)
    var clip by mutableStateOf(MediaClip())
        private set
    var quality by mutableIntStateOf(60)
    var fps by mutableIntStateOf(12)
    var soundChoice by mutableStateOf(SoundChoice.NONE)
        private set
    var originalSound by mutableStateOf<SoundSource?>(null)
        private set
    var soundFile by mutableStateOf<SoundSource?>(null)
        private set
    var soundClip by mutableStateOf(MediaClip())
        private set
    /** Whether the video's own sound covers the same part of it as the picture. */
    var matchPicture by mutableStateOf(true)
        private set
    var tags by mutableStateOf<StickerTags?>(null)
    var result by mutableStateOf<StickerResult?>(null)
        private set
    private var untouched: List<Any?>? = null

    private val clipLimit: Long
        get() = if (editing || source?.kind == StickerKind.ANIMATED) EDITED_STICKER_CLIP_LIMIT_MS
        else STICKER_CLIP_LIMIT_MS

    val videoClipLimit get() = clipLimit

    /** The longest the chosen sound may be. The sound a sticker came with may stay as long as it is. */
    val soundLimit: Long
        get() = if (soundChoice == SoundChoice.ORIGINAL) originalSound?.durationMs ?: clipLimit else clipLimit

    val look: StickerLook
        get() = StickerLook(crop, clip, quality, fps, mirrored, quarterTurns, shape, border, texts)

    /** The picture's size once turned. */
    val orientedSize: Pair<Int, Int>
        get() {
            val loaded = source ?: return 1 to 1
            return if (quarterTurns % 2 == 0) loaded.width to loaded.height else loaded.height to loaded.width
        }

    private fun snapshot(): List<Any?> = listOf(
        look, soundChoice, soundClip.takeIf { soundChoice != SoundChoice.NONE }, soundFile?.uri, tags
    )

    val edited: Boolean get() = untouched?.let { it != snapshot() } == true

    /** The file the sound is cut from and its length, or null for a silent sticker. */
    val soundOrigin: Pair<Uri, Long>?
        get() = when (soundChoice) {
            SoundChoice.NONE -> null
            SoundChoice.ORIGINAL -> originalSound?.let { it.uri to it.durationMs }
            SoundChoice.VIDEO -> source?.let { it.uri to it.durationMs }
            SoundChoice.FILE -> soundFile?.let { it.uri to it.durationMs }
        }

    /** The sticker's sound stays exactly as it was. */
    val keepsOriginalSound: Boolean
        get() = soundChoice == SoundChoice.ORIGINAL && originalSound?.let { soundClip == MediaClip(0L, it.durationMs) } == true

    /** The sound is the video player's own: same file, same part. */
    val soundFromPicture: Boolean get() = soundChoice == SoundChoice.VIDEO && matchPicture

    fun load(loaded: StickerSource, sound: SoundSource?) {
        source = loaded
        clip = fitClip(0L, clipLimit, loaded.durationMs, clipLimit)
        if (loaded.kind == StickerKind.ANIMATED) {
            quality = 75
            fps = STICKER_FPS_RANGE.last
        }
        if (sound != null) {
            originalSound = sound
            soundChoice = SoundChoice.ORIGINAL
            soundClip = MediaClip(0L, sound.durationMs)
        }
        untouched = snapshot()
    }

    fun turn() {
        quarterTurns = (quarterTurns + 1) % 4
        crop = turnedCrop(crop)
    }

    /** Mirrors the picture as it is shown, whichever way it has been turned. */
    fun mirror() {
        mirrored = !mirrored
        quarterTurns = (4 - quarterTurns) % 4
        crop = mirroredCrop(crop)
    }

    fun addText(vararg added: StickerText) {
        texts = (texts + added).take(TEXT_LIMIT)
        selectedText = texts.lastIndex
    }

    fun changeText(index: Int, changed: StickerText) {
        if (index in texts.indices) texts = texts.toMutableList().also { it[index] = changed }
    }

    fun removeText(index: Int) {
        if (index !in texts.indices) return
        texts = texts.filterIndexed { at, _ -> at != index }
        selectedText = -1
    }

    fun trimVideo(trimmed: MediaClip) {
        clip = trimmed
        if (soundFromPicture) soundClip = trimmed
    }

    fun trimSound(trimmed: MediaClip) {
        if (soundFromPicture) trimVideo(trimmed) else soundClip = trimmed
    }

    fun matchSoundToPicture(match: Boolean) {
        matchPicture = match
        if (match) soundClip = clip
    }

    fun chooseSound(choice: SoundChoice) {
        if (choice == soundChoice) return
        soundChoice = choice
        when (choice) {
            SoundChoice.NONE -> Unit
            SoundChoice.ORIGINAL -> originalSound?.let { soundClip = MediaClip(0L, it.durationMs) }
            SoundChoice.VIDEO -> {
                soundClip = clip
                matchPicture = true
            }
            SoundChoice.FILE -> soundFile?.let { soundClip = startingClip(it) }
        }
    }

    /** A new sound starts out as long as the moving picture, so that the two loop together. */
    private fun startingClip(sound: SoundSource): MediaClip {
        val length = if (source?.moving == true) clip.lengthMs else clipLimit
        return fitClip(0L, length, sound.durationMs, clipLimit)
    }

    fun useSoundFile(file: SoundSource) {
        soundFile = file
        soundChoice = SoundChoice.FILE
        soundClip = startingClip(file)
    }

    /** Pack details arrive separately from the picture. */
    fun useTags(loaded: StickerTags) {
        tags = loaded
        if (untouched != null) untouched = snapshot()
    }

    fun finish(built: StickerResult) {
        discardResult()
        result = built
    }

    fun discardResult() {
        result?.delete()
        result = null
    }

    /** Hands the built files to the sender, which owns them from now on. */
    fun takeResult(): StickerResult? = result.also { result = null }
}

private const val TEXT_LIMIT = 12

internal enum class StickerTab(val label: Int) {
    CROP(R.string.attachment_crop),
    TEXT(R.string.attachment_text),
    CLIP(R.string.sticker_trim),
    SOUND(R.string.sticker_sound),
    DETAILS(R.string.sticker_details)
}

private fun StickerKind.tabs(): List<StickerTab> =
    if (this == StickerKind.IMAGE) StickerTab.entries - StickerTab.CLIP else StickerTab.entries

/** Full-screen sticker maker: cut and write on a picture, video or sticker, add sound and details, send. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerMaker(
    state: StickerMakerState,
    savedTags: suspend () -> StickerTags,
    onDismiss: () -> Unit,
    onSave: (StickerResult) -> Unit,
    onSend: (StickerResult, StickerTags) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voicePlayer = LocalVoicePlayer.current
    var tab by rememberSaveable(state.uri) { mutableStateOf<StickerTab?>(null) }
    var loadFailed by remember(state) { mutableStateOf(false) }
    var error by remember(state) { mutableStateOf<Int?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var buildJob by remember { mutableStateOf<Job?>(null) }
    var building by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    /** The text being typed: its index, or -1 for a new one. */
    var typing by rememberSaveable(state.uri) { mutableStateOf<Int?>(null) }

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                state.useSoundFile(inspectSoundSource(context, uri))
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.sticker_no_sound_in_file
            }
        }
    }
    fun pickSound() = soundPicker.launch(arrayOf("audio/*", "video/*"))

    LaunchedEffect(state) {
        voicePlayer.stop()
        if (state.tags == null) {
            val own = if (state.editing) {
                withContext(Dispatchers.IO) { Uri.parse(state.uri).path?.let(::stickerOwnTags) }
            } else null
            state.useTags(own ?: savedTags())
        }
        if (state.source != null) return@LaunchedEffect
        try {
            val source = inspectStickerSource(context, Uri.parse(state.uri))
            val sound = state.originalSoundPath?.let { inspectSoundSource(context, Uri.fromFile(File(it))) }
            state.load(source, sound)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StickerMaker", "could not open the source", e)
            loadFailed = true
        } catch (e: OutOfMemoryError) {
            Log.w("StickerMaker", "out of memory while opening the source", e)
            loadFailed = true
        }
    }

    fun build(source: StickerSource, tags: StickerTags) {
        building = true
        error = null
        progress = 0f
        buildJob = scope.launch {
            var sticker: BuiltSticker? = null
            var sound: File? = null
            var finished = false
            try {
                val origin = state.soundOrigin
                val soundClip = state.soundClip
                val keep = state.keepsOriginalSound
                val pictureShare = if (origin == null) 1f else 0.8f
                sticker = buildSticker(context, source, state.look, tags) { progress = it * pictureShare }
                if (origin != null) {
                    sound = if (keep) copyStickerSound(context, origin.first)
                    else buildStickerSound(context, origin.first, soundClip) {
                        progress = pictureShare + it * (1f - pictureShare)
                    }
                }
                val seconds = ((soundClip.lengthMs + 999) / 1000).toInt()
                state.finish(StickerResult(sticker, sound, seconds))
                finished = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: StickerTooLargeException) {
                error = R.string.sticker_too_large
            } catch (e: Exception) {
                Log.w("StickerMaker", "could not make the sticker", e)
                error = R.string.sticker_failed
            } catch (e: OutOfMemoryError) {
                Log.w("StickerMaker", "out of memory while making the sticker", e)
                error = R.string.sticker_too_large
            } finally {
                if (!finished) {
                    sticker?.file?.delete()
                    sound?.delete()
                }
                building = false
            }
        }
    }

    // Back steps out one level at a time: building, then the preview, then the maker.
    fun back() {
        when {
            building -> buildJob?.cancel()
            state.result != null -> state.discardResult()
            state.edited -> confirmDiscard = true
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = ::back,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val sideBySide = maxWidth > maxHeight && maxHeight < 480.dp
                val sideWidth = minOf(360.dp, maxWidth / 2)
                val panelHeight = minOf(264.dp, maxHeight * 0.38f)
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = ::back) {
                            Icon(Icons.Filled.Close, stringResource(R.string.ui_close))
                        }
                        Text(
                            stringResource(
                                when {
                                    state.result != null -> R.string.sticker_preview
                                    state.editing -> R.string.sticker_edit
                                    else -> R.string.sticker_new
                                }
                            ),
                            Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    val source = state.source
                    val tags = state.tags
                    val result = state.result
                    when {
                        loadFailed -> CenteredColumn {
                            Text(stringResource(R.string.attachment_preview_failed), color = MaterialTheme.colorScheme.error)
                            Button(onClick = onDismiss) { Text(stringResource(R.string.ui_close)) }
                        }
                        source == null || tags == null -> CenteredColumn {
                            AttachmentProcessingProgress(stringResource(R.string.attachment_loading_preview), null)
                        }
                        building -> CenteredColumn {
                            AttachmentProcessingProgress(stringResource(R.string.sticker_creating), progress)
                            TextButton(onClick = { buildJob?.cancel() }) { Text(stringResource(R.string.ui_cancel)) }
                        }
                        result != null -> StickerResultView(
                            result,
                            onEdit = state::discardResult,
                            onSave = { onSave(result) },
                            onSend = { state.takeResult()?.let { onSend(it, tags) } }
                        )
                        else -> {
                            val tabs = source.kind.tabs()
                            val shownTab = tab?.takeIf { it in tabs } ?: tabs.first()
                            val preview: @Composable ColumnScope.() -> Unit = {
                                StickerEditPreview(
                                    state, source, shownTab,
                                    onEditText = { typing = it },
                                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                                )
                            }
                            val controls: @Composable ColumnScope.() -> Unit = {
                                PrimaryScrollableTabRow(
                                    selectedTabIndex = tabs.indexOf(shownTab),
                                    edgePadding = 12.dp,
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    tabs.forEach { entry ->
                                        Tab(
                                            selected = entry == shownTab,
                                            onClick = { tab = entry },
                                            text = { Text(stringResource(entry.label), maxLines = 1) }
                                        )
                                    }
                                }
                                Surface(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.surfaceContainer
                                ) {
                                    key(shownTab) {
                                        Column(
                                            Modifier.height(panelHeight).verticalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            when (shownTab) {
                                                StickerTab.CROP -> CropOptions(state)
                                                StickerTab.TEXT -> TextOptions(state) { typing = it }
                                                StickerTab.CLIP -> ClipControls(
                                                    source.durationMs, state.clip, state.videoClipLimit, state::trimVideo
                                                )
                                                StickerTab.SOUND -> SoundOptions(state, source, ::pickSound)
                                                StickerTab.DETAILS -> DetailOptions(state, source, tags)
                                            }
                                        }
                                    }
                                }
                                error?.let {
                                    Text(
                                        stringResource(it), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Button(
                                    onClick = { build(source, tags) },
                                    enabled = state.soundChoice != SoundChoice.FILE || state.soundFile != null,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                                        .heightIn(min = 56.dp)
                                ) { Text(stringResource(R.string.sticker_create)) }
                            }
                            if (sideBySide) Row(Modifier.weight(1f)) {
                                Column(Modifier.weight(1f).fillMaxHeight(), content = preview)
                                Column(
                                    Modifier.width(sideWidth).fillMaxHeight().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.Bottom,
                                    content = controls
                                )
                            } else {
                                preview()
                                controls()
                            }
                        }
                    }
                }
            }
        }
        typing?.let { index ->
            StickerTextDialog(
                existing = state.texts.getOrNull(index),
                onDismiss = { typing = null },
                onConfirm = { text ->
                    typing = null
                    val existing = state.texts.getOrNull(index)
                    if (existing == null) state.addText(StickerText(text))
                    else state.changeText(index, existing.copy(text = text))
                }
            )
        }
        if (confirmDiscard) AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.attachment_discard_title)) },
            text = { Text(stringResource(R.string.sticker_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDismiss()
                }) { Text(stringResource(R.string.attachment_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.attachment_keep_editing)) }
            }
        )
    }
}

@Composable
private fun ColumnScope.CenteredColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

internal fun ExoPlayer.setClip(uri: Uri, clip: MediaClip) {
    setMediaItem(
        MediaItem.Builder().setUri(uri).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.startMs).setEndPositionMs(clip.endMs).build()
        ).build()
    )
    prepare()
}

@Composable
private fun ColumnScope.StickerResultView(
    result: StickerResult,
    onEdit: () -> Unit,
    onSave: () -> Unit,
    onSend: () -> Unit
) {
    val context = LocalContext.current
    var saved by remember(result) { mutableStateOf(false) }
    /** Counts the times the sound began, so that the animation begins with it. */
    var starts by remember(result) { mutableIntStateOf(0) }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(272.dp).clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            StickerImage(result.sticker.file.absolutePath, Modifier.size(256.dp), restartKey = starts)
        }
        Text(
            listOfNotNull(
                Formatter.formatShortFileSize(context, result.sticker.bytes.toLong()),
                stringResource(if (result.sticker.animated) R.string.sticker_animated else R.string.sticker_still),
                result.sound?.let { stringResource(R.string.sticker_with_sound) }
            ).joinToString(" · "),
            style = MaterialTheme.typography.titleSmall
        )
        result.sound?.let { sound ->
            val player = rememberAttachmentPlayer()
            DisposableEffect(player) {
                val listener = object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying && player.currentPosition < 200) starts++
                    }
                }
                player.addListener(listener)
                onDispose { player.removeListener(listener) }
            }
            LaunchedEffect(player, sound) { player.preview(Uri.fromFile(sound), true) }
            AttachmentPlaybackControls(player, Modifier.fillMaxWidth())
        }
    }
    OutlinedButton(
        onClick = { saved = true; onSave() },
        enabled = !saved,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp)
    ) {
        Icon(if (saved) Icons.Filled.Star else Icons.Filled.StarOutline, null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (saved) R.string.sticker_saved else R.string.sticker_add_favorite))
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(R.string.attachment_edit_short))
        }
        Button(onClick = onSend, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
            Text(stringResource(R.string.sticker_send))
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.Send, null)
        }
    }
}

package com.whatsgo2.app.ui.updates

import kotlinx.coroutines.withContext

import kotlinx.coroutines.Dispatchers

import com.whatsgo2.app.ui.chat.setClip
import com.whatsgo2.app.ui.chat.AttachmentLibrary
import com.whatsgo2.app.ui.chat.AttachmentLibrarySheet
import com.whatsgo2.app.ui.chat.LibraryMediaKind
import com.whatsgo2.app.core.copyDocumentToCache
import com.whatsgo2.app.data.media.convertAudioToOpus
import com.whatsgo2.app.data.media.getAudioDuration
import com.whatsgo2.app.data.media.generateWaveform

import com.whatsgo2.app.ui.chat.AttachmentEditorState

import com.whatsgo2.app.ui.chat.AttachmentEditor

import com.whatsgo2.app.data.media.MediaClip

import androidx.media3.common.Player

import androidx.compose.material.icons.filled.Edit

import android.media.MediaMetadataRetriever

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import com.whatsgo2.app.core.VoiceRecorder
import com.whatsgo2.app.data.media.AttachmentQuality
import com.whatsgo2.app.data.media.exportAttachment
import com.whatsgo2.app.data.media.inspectAttachment
import com.whatsgo2.app.ui.chat.AttachmentPlaybackControls
import com.whatsgo2.app.ui.chat.CaptionField
import com.whatsgo2.app.ui.chat.VideoTexture
import com.whatsgo2.app.ui.chat.formatClock
import com.whatsgo2.app.ui.chat.preview
import com.whatsgo2.app.ui.chat.rememberAttachmentPlayer
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialFast
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Status backgrounds. These are content sent to other people, not theme colours, so they are
 * the same in light and dark mode. Each is dark enough for white text.
 */
internal val StatusColors = listOf(
    0xFF5E35B1L, 0xFF3949ABL, 0xFF00796BL, 0xFF2E7D32L, 0xFF827717L,
    0xFFE65100L, 0xFFC62828L, 0xFFAD1457L, 0xFF6A1B9AL, 0xFF4E342EL, 0xFF37474FL, 0xFF000000L
)

private enum class StatusMode(val label: Int) {
    TEXT(R.string.ui_status_text), PHOTO(R.string.ui_image), VIDEO(R.string.ui_video), VOICE(R.string.ui_status_voice)
}

/** WhatsApp limits a video status to this long. */
private const val VIDEO_STATUS_LIMIT_MS = 60_000L

/** WhatsApp limits a voice status to this long. */
private const val VOICE_STATUS_LIMIT_SEC = 30

internal fun statusVoiceDuration(seconds: Int): Int = seconds.coerceIn(0, VOICE_STATUS_LIMIT_SEC)

/** Full-screen editor for a new status: text on a colour, a photo or video with a caption, or a voice note. */
@Composable
fun StatusComposerSheet(
    onDismiss: () -> Unit,
    onPostText: (String, Long) -> Unit,
    onPostImage: (String, String) -> Unit,
    onPostVideo: (String, String) -> Unit,
    onPostVoice: (path: String, seconds: Int, waveform: ByteArray, background: Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(StatusMode.TEXT) }
    var text by rememberSaveable { mutableStateOf("") }
    var caption by rememberSaveable { mutableStateOf("") }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // photo edits are made with the chat's editor and kept as a file until posted
    var editedPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPhoto by remember { mutableStateOf(false) }
    fun dropEdit() { editedPhoto?.let { File(it).delete() }; editedPhoto = null }
    // the part of a picked video to post
    var videoDuration by remember { mutableLongStateOf(0L) }
    var trim by remember { mutableStateOf<MediaClip?>(null) }
    LaunchedEffect(picked, mode) {
        videoDuration = 0L
        trim = null
        val uri = picked ?: return@LaunchedEffect
        if (mode != StatusMode.VIDEO) return@LaunchedEffect
        val duration = withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(context, Uri.parse(uri))
                        extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally { release() }
                }
            }.getOrDefault(0L)
        }
        videoDuration = duration
        if (duration > 0) trim = fitTrim(0L, minOf(duration, VIDEO_STATUS_LIMIT_MS), duration, VIDEO_STATUS_LIMIT_MS)
    }

    // voice
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var voice by remember { mutableStateOf<VoiceRecorder.Result?>(null) }
    val latestVoice by rememberUpdatedState(voice)
    val latestEdit by rememberUpdatedState(editedPhoto)
    var posted by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            if (!posted) {
                latestVoice?.let { File(it.path).delete() }
                latestEdit?.let { File(it).delete() }
            }
        }
    }
    fun stopRecording() {
        if (!recording) return
        recording = false
        scope.launch {
            val result = recorder.stop()
            if (result != null && result.seconds >= 1) voice = result else result?.let { File(it.path).delete() }
        }
    }
    fun startRecording() {
        voice?.let { File(it.path).delete() }
        voice = null
        recordedSeconds = 0
        recording = recorder.start(scope)
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            recordedSeconds++
            if (recordedSeconds >= VOICE_STATUS_LIMIT_SEC) stopRecording()
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
    }
    fun toggleRecording() {
        when {
            recording -> stopRecording()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> startRecording()
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var library by remember { mutableStateOf<AttachmentLibrary?>(null) }
    fun importVoice(uri: Uri) {
        preparing = true
        failed = false
        scope.launch {
            var source: String? = null
            var converted: String? = null
            try {
                source = withContext(Dispatchers.IO) { copyDocumentToCache(context, uri)?.first }
                val path = source ?: error("Cannot read audio")
                val duration = getAudioDuration(context, path)
                check(duration > 0)
                converted = convertAudioToOpus(context, path, endMs = if (duration > VOICE_STATUS_LIMIT_SEC) VOICE_STATUS_LIMIT_SEC * 1000L else Long.MAX_VALUE) { }
                val output = converted ?: error("Cannot convert audio")
                val waveform = generateWaveform(output) ?: ByteArray(50) { 10 }
                voice?.let { File(it.path).delete() }
                voice = VoiceRecorder.Result(output, statusVoiceDuration(duration), waveform)
                converted = null
                if (output == source) source = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                source?.let { File(it).delete() }
                converted?.let { File(it).delete() }
                preparing = false
            }
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importVoice(uri)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            dropEdit()
            picked = uri.toString()
        }
    }
    fun pick() {
        library = AttachmentLibrary.GALLERY
    }
    fun switchTo(next: StatusMode) {
        if (next == mode) return
        if (recording) stopRecording()
        if (next == StatusMode.PHOTO || next == StatusMode.VIDEO) {
            if (next != mode) picked = null
            pick()
        }
        mode = next
        failed = false
    }

    val background = Color(StatusColors[colorIndex].toInt())
    val surfaceColor by animateColorAsState(
        when (mode) {
            StatusMode.TEXT, StatusMode.VOICE -> background
            else -> Color.Black
        },
        effectsDefault(), label = "status-background"
    )
    val ready = !preparing && !recording && when (mode) {
        StatusMode.TEXT -> text.isNotBlank()
        StatusMode.PHOTO -> picked != null
        StatusMode.VIDEO -> picked != null && videoDuration > 0 && trim != null
        StatusMode.VOICE -> voice != null
    }

    fun post() {
        if (!ready) return
        when (mode) {
            StatusMode.TEXT -> {
                posted = true
                onPostText(text.trim(), StatusColors[colorIndex])
                onDismiss()
            }
            StatusMode.VOICE -> voice?.let {
                posted = true
                onPostVoice(it.path, it.seconds, it.waveform, StatusColors[colorIndex])
                onDismiss()
            }
            StatusMode.PHOTO, StatusMode.VIDEO -> {
                val uri = picked ?: return
                preparing = true
                failed = false
                scope.launch {
                    try {
                        // an edited photo is sent instead of the picked one
                        val source = editedPhoto?.let { Uri.fromFile(File(it)) } ?: Uri.parse(uri)
                        val edit = inspectAttachment(context, source)
                        // photos are sent as JPEG; videos as they are, cut to the chosen part
                        val quality = if (edit.video) AttachmentQuality.ORIGINAL else AttachmentQuality.STANDARD
                        val cut = trim?.takeIf { edit.video && (it.startMs > 0 || it.endMs < videoDuration - 100) }
                        val file = exportAttachment(context, edit.copy(quality = quality, trim = cut)) {}
                        dropEdit()
                        posted = true
                        if (edit.video) onPostVideo(file.absolutePath, caption.trim())
                        else onPostImage(file.absolutePath, caption.trim())
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        preparing = false
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (recording) stopRecording() else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        library?.let { current ->
            AttachmentLibrarySheet(
                library = current,
                kinds = if (current == AttachmentLibrary.GALLERY) setOf(if (mode == StatusMode.VIDEO) LibraryMediaKind.VIDEO else LibraryMediaKind.PHOTO) else null,
                selectionLimit = 1,
                onDismiss = { library = null },
                onOpenSystemPicker = {
                    library = null
                    if (current == AttachmentLibrary.AUDIO) audioPicker.launch(arrayOf("audio/*"))
                    else photoPicker.launch(PickVisualMediaRequest(if (mode == StatusMode.VIDEO) ActivityResultContracts.PickVisualMedia.VideoOnly else ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onConfirm = { uris ->
                    library = null
                    uris.firstOrNull()?.let { uri ->
                        if (current == AttachmentLibrary.AUDIO) importVoice(uri)
                        else { dropEdit(); picked = uri.toString() }
                    }
                }
            )
        }
        val toEdit = editedPhoto?.let { Uri.fromFile(File(it)).toString() } ?: picked
        if (editingPhoto && toEdit != null) {
            val editor = remember(toEdit) { AttachmentEditorState(listOf(toEdit)) }
            AttachmentEditor(
                state = editor,
                statusMode = true,
                onDismiss = { editingPhoto = false },
                onSend = { prepared ->
                    dropEdit()
                    editedPhoto = prepared.firstOrNull()?.file?.absolutePath
                    prepared.drop(1).forEach { it.file.delete() }
                    editingPhoto = false
                }
            )
        }
        Surface(Modifier.fillMaxSize(), color = surfaceColor, contentColor = Color.White) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.ui_close)) }
                    Text(
                        stringResource(R.string.ui_new_status),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (mode) {
                        StatusMode.TEXT -> TextStatusEditor(text) { text = it.take(700) }
                        StatusMode.VOICE -> VoiceStatusRecorder(
                            recording = recording,
                            seconds = if (recording) recordedSeconds else voice?.seconds ?: 0,
                            recorded = voice,
                            onToggle = ::toggleRecording,
                            onPick = { library = AttachmentLibrary.AUDIO },
                            onDiscard = {
                                voice?.let { File(it.path).delete() }
                                voice = null
                            }
                        )
                        StatusMode.PHOTO, StatusMode.VIDEO -> MediaStatusPreview(
                            uri = picked,
                            video = mode == StatusMode.VIDEO,
                            editedPhoto = editedPhoto,
                            durationMs = videoDuration,
                            trim = trim,
                            onTrim = { trim = it },
                            onPick = { pick() },
                            onEdit = { editingPhoto = true }
                        )
                    }
                    if (preparing) CircularProgressIndicator(color = Color.White)
                }
                if (failed) Text(
                    stringResource(R.string.attachment_export_failed),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = Color.White
                )
                if (mode == StatusMode.PHOTO || mode == StatusMode.VIDEO) {
                    if (picked != null) CaptionField(caption, { caption = it }, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                } else {
                    ColorSwatches(colorIndex) { colorIndex = it }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        ConnectedChoiceRow(
                            options = StatusMode.entries.map { ChoiceOption(stringResource(it.label)) },
                            selectedIndex = mode.ordinal,
                            onSelect = { switchTo(StatusMode.entries[it]) },
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                    FilledIconButton(
                        onClick = ::post,
                        enabled = ready,
                        modifier = Modifier.size(56.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.ui_post))
                    }
                }
            }
        }
    }
}

@Composable
private fun TextStatusEditor(text: String, onChange: (String) -> Unit) {
    // long statuses shrink so that more of them fits
    val size = when {
        text.length < 40 -> 34.sp
        text.length < 120 -> 28.sp
        text.length < 300 -> 22.sp
        else -> 18.sp
    }
    val style = TextStyle(color = Color.White, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val label = stringResource(R.string.ui_type_a_status)
    BasicTextField(
        value = text,
        onValueChange = onChange,
        textStyle = style,
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().padding(24.dp).semantics { contentDescription = label },
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center) {
                if (text.isEmpty()) Text(label, style = style.copy(color = Color.White.copy(alpha = 0.6f)))
                inner()
            }
        }
    )
}

@Composable
private fun ColorSwatches(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StatusColors.forEachIndexed { index, color ->
            val isSelected = index == selected
            val ring by animateDpAsState(if (isSelected) 3.dp else 1.dp, spatialFast(), label = "swatch")
            val name = stringResource(R.string.ui_background_colour_x, index + 1)
            Box(
                Modifier.size(48.dp)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(index) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(color.toInt()))
                        .border(ring, Color.White.copy(alpha = if (isSelected) 1f else 0.5f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun VoiceStatusRecorder(
    recording: Boolean,
    seconds: Int,
    recorded: VoiceRecorder.Result?,
    onToggle: () -> Unit,
    onPick: () -> Unit,
    onDiscard: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "${formatClock(seconds)} / ${formatClock(VOICE_STATUS_LIMIT_SEC)}",
            style = MaterialTheme.typography.displaySmall
        )
        val size by animateDpAsState(if (recording) 112.dp else 96.dp, spatialFast(), label = "record-size")
        FilledIconButton(
            onClick = onToggle,
            modifier = Modifier.size(size),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black)
        ) {
            Icon(
                if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                stringResource(if (recording) R.string.ui_stop_recording else R.string.ui_record_voice),
                Modifier.size(40.dp)
            )
        }
        Text(
            stringResource(
                when {
                    recording -> R.string.ui_tap_to_stop
                    recorded != null -> R.string.ui_listen_or_record_again
                    else -> R.string.ui_tap_to_record_voice_status
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        if (!recording) {
            FilledTonalButton(onClick = onPick) { Text(stringResource(R.string.ui_choose_status_audio)) }
            Text(stringResource(R.string.ui_status_audio_limit), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        if (recorded != null && !recording) {
            val player = rememberAttachmentPlayer()
            LaunchedEffect(player, recorded.path) { player.preview(Uri.fromFile(File(recorded.path)), false) }
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                    AttachmentPlaybackControls(player, Modifier.padding(8.dp))
                }
                IconButton(onClick = onDiscard) { Icon(Icons.Filled.Delete, stringResource(R.string.ui_delete_recording)) }
            }
        }
    }
}

@Composable
private fun MediaStatusPreview(
    uri: String?,
    video: Boolean,
    editedPhoto: String?,
    durationMs: Long,
    trim: MediaClip?,
    onTrim: (MediaClip) -> Unit,
    onPick: () -> Unit,
    onEdit: () -> Unit
) {
    if (uri == null) {
        FilledTonalButton(onClick = onPick, modifier = Modifier.heightIn(min = 56.dp)) {
            Icon(if (video) Icons.Filled.Videocam else Icons.Filled.Image, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (video) R.string.ui_choose_a_video else R.string.ui_choose_a_photo))
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.attachment_edit_short), color = Color.White)
            }
            TextButton(onClick = onPick) { Text(stringResource(R.string.ui_change), color = Color.White) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (video) {
                val player = rememberAttachmentPlayer()
                var position by remember { mutableLongStateOf(0L) }
                val videoUri = editedPhoto?.let { Uri.fromFile(File(it)).toString() } ?: uri
                var videoRatio by remember(videoUri) { mutableFloatStateOf(1f) }
                DisposableEffect(player, videoUri) {
                    val listener = object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                            if (videoSize.width > 0 && videoSize.height > 0) videoRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                        }
                    }
                    player.addListener(listener)
                    onDispose { player.removeListener(listener) }
                }
                LaunchedEffect(player, videoUri, trim) {
                    // wait for a drag on the trimmer to settle, then loop the chosen part
                    delay(200)
                    player.repeatMode = Player.REPEAT_MODE_ONE
                    if (trim != null) player.setClip(Uri.parse(videoUri), trim) else player.preview(Uri.parse(videoUri), false)
                    player.play()
                }
                LaunchedEffect(player, trim) {
                    while (true) {
                        position = (trim?.startMs ?: 0L) + player.currentPosition
                        delay(100)
                    }
                }
                Column(Modifier.fillMaxSize()) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val width = minOf(maxWidth, maxHeight * videoRatio)
                        VideoTexture(player, Modifier.size(width, width / videoRatio))
                    }
                    if (trim != null && durationMs > 0) VideoTrimmer(
                        uri = uri, durationMs = durationMs, clip = trim, maxMs = VIDEO_STATUS_LIMIT_MS,
                        positionMs = position, onChange = onTrim, modifier = Modifier.padding(top = 12.dp)
                    )
                }
            } else {
                AsyncImage(editedPhoto?.let(::File) ?: uri, null, Modifier.fillMaxSize().clip(MaterialTheme.shapes.large), contentScale = ContentScale.Fit)
            }
        }
    }
}

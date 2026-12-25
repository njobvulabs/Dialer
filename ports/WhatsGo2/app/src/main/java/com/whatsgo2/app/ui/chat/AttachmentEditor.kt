package com.whatsgo2.app.ui.chat

import android.text.format.Formatter
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.toSize
import coil3.request.ImageRequest
import com.whatsgo2.app.data.media.estimatedBytes
import com.whatsgo2.app.data.media.MediaClip
import com.whatsgo2.app.data.media.zoomText
import com.whatsgo2.app.ui.updates.VideoTrimmer
import kotlinx.coroutines.delay
import android.graphics.RectF
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.spatialNoBounce
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.data.media.CropFrame
import com.whatsgo2.app.data.media.AttachmentEdit
import com.whatsgo2.app.data.media.AttachmentQuality
import com.whatsgo2.app.data.media.MediaMark
import com.whatsgo2.app.data.media.MediaPoint
import com.whatsgo2.app.data.media.OverlayFont
import com.whatsgo2.app.data.media.drawMediaMarks
import com.whatsgo2.app.data.media.exportAttachment
import com.whatsgo2.app.data.media.generateImageThumbnail
import com.whatsgo2.app.data.media.generateVideoThumbnail
import com.whatsgo2.app.data.media.inspectAttachment
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PreparedAttachment(
    val file: File,
    val video: Boolean,
    val viewOnce: Boolean,
    val thumbnail: ByteArray?,
    val caption: String = ""
)

private enum class EditorTool { CROP, DRAW, TEXT }
private enum class Brush { PEN, HIGHLIGHTER, ERASER }

/** Everything being edited. Held outside the composition so that rotation keeps it. */
@Stable
internal class AttachmentEditorState(val uris: List<String>) {
    var drafts by mutableStateOf<List<AttachmentEdit>?>(null)
        private set
    var index by mutableIntStateOf(0)
    private var originals: List<AttachmentEdit> = emptyList()
    private var undoStacks by mutableStateOf<Map<Int, List<List<MediaMark>>>>(emptyMap())
    private var redoStacks by mutableStateOf<Map<Int, List<List<MediaMark>>>>(emptyMap())

    val current: AttachmentEdit? get() = drafts?.getOrNull(index)
    val edited: Boolean get() = drafts != null && drafts != originals
    val canUndo: Boolean get() = !undoStacks[index].isNullOrEmpty()
    val canRedo: Boolean get() = !redoStacks[index].isNullOrEmpty()

    fun load(items: List<AttachmentEdit>) {
        originals = items
        drafts = items
    }

    /** Replaces the shown item without adding an undo step. */
    fun update(edit: AttachmentEdit) {
        drafts = drafts?.toMutableList()?.apply { this[index] = edit }
    }

    /** Sets the shown item's marks; [previous] is what undo goes back to. */
    fun applyMarks(marks: List<MediaMark>, previous: List<MediaMark> = current?.marks.orEmpty()) {
        val edit = current ?: return
        if (previous != marks) {
            undoStacks = undoStacks + (index to (undoStacks[index].orEmpty() + listOf(previous)).takeLast(30))
            redoStacks = redoStacks - index
        }
        update(edit.copy(marks = marks))
    }

    /** Turns the shown item a quarter clockwise. The undo steps turn with it, so they still fit. */
    fun rotate() {
        val edit = current ?: return
        fun List<List<MediaMark>>.turned() = map { marks -> marks.map { it.rotatedClockwise() } }
        undoStacks[index]?.let { undoStacks = undoStacks + (index to it.turned()) }
        redoStacks[index]?.let { redoStacks = redoStacks + (index to it.turned()) }
        update(edit.rotatedClockwise())
    }

    fun undo() {
        val edit = current ?: return
        val stack = undoStacks[index]?.takeIf { it.isNotEmpty() } ?: return
        redoStacks = redoStacks + (index to redoStacks[index].orEmpty() + listOf(edit.marks))
        undoStacks = undoStacks + (index to stack.dropLast(1))
        update(edit.copy(marks = stack.last()))
    }

    fun redo() {
        val edit = current ?: return
        val stack = redoStacks[index]?.takeIf { it.isNotEmpty() } ?: return
        undoStacks = undoStacks + (index to undoStacks[index].orEmpty() + listOf(edit.marks))
        redoStacks = redoStacks + (index to stack.dropLast(1))
        update(edit.copy(marks = stack.last()))
    }
}

@Composable
internal fun AttachmentEditor(
    state: AttachmentEditorState,
    onDismiss: () -> Unit,
    onSend: (List<PreparedAttachment>) -> Unit,
    /** Editing a photo for a status: no caption or view-once here, the status has its own. */
    statusMode: Boolean = false,
    /** False in channels. */
    allowViewOnce: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cropDraft by remember(state) { mutableStateOf<CropFrame?>(null) }
    var tool by remember(state) { mutableStateOf<EditorTool?>(null) }
    var brush by remember { mutableStateOf(Brush.PEN) }
    var ink by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var thickness by remember { mutableFloatStateOf(0.012f) }
    var selectedText by remember(state) { mutableIntStateOf(-1) }
    /** Index of the text being typed: -1 for a new one, null when the dialog is closed. */
    var textTarget by remember(state) { mutableStateOf<Int?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var loadFailed by remember(state) { mutableStateOf(false) }
    var exportFailed by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var itemProgress by remember { mutableStateOf<Float?>(null) }
    var exportingIndex by remember { mutableIntStateOf(0) }
    var exportJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(state) {
        if (state.drafts != null) return@LaunchedEffect
        try {
            state.load(state.uris.map { inspectAttachment(context, Uri.parse(it)) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    // an export error is stale once anything about the media changes
    LaunchedEffect(state.drafts, state.index) { exportFailed = false }

    fun send(draftList: List<AttachmentEdit>) {
        exporting = true
        exportFailed = false
        tool = null
        exportJob = scope.launch {
            val prepared = mutableListOf<PreparedAttachment>()
            val files = mutableListOf<File>()
            var handedOff = false
            try {
                draftList.forEachIndexed { i, edit ->
                    exportingIndex = i
                    itemProgress = null
                    val output = exportAttachment(context, edit) { progress ->
                        itemProgress = progress?.times(0.9f)
                    }
                    files += output
                    val thumbnail = if (edit.viewOnce) null else withContext(Dispatchers.IO) {
                        if (edit.video) generateVideoThumbnail(output.path) else generateImageThumbnail(output.path)
                    }
                    val caption = if (edit.viewOnce) "" else edit.caption.trim()
                    prepared += PreparedAttachment(output, edit.video, edit.viewOnce, thumbnail, caption)
                    itemProgress = 1f
                }
                onSend(prepared)
                handedOff = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                exportFailed = true
            } finally {
                if (!handedOff) files.forEach { it.delete() }
                exporting = false
            }
        }
    }

    fun show(index: Int) {
        state.index = index
        tool = null
        selectedText = -1
    }

    fun close() {
        when {
            cropDraft != null -> cropDraft = null
            exporting -> Unit
            state.edited -> confirmDiscard = true
            else -> onDismiss()
        }
    }

    // Back leaves the active tool first; the close button leaves the editor.
    fun back() {
        if (cropDraft == null && tool != null) tool = null else close()
    }

    Dialog(onDismissRequest = ::back,
        properties = DialogProperties(
            usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false
        )) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            // the keyboard is padded inside, so that opening it does not switch to the side by side layout
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
            ) {
                // A short, wide window puts the controls beside the picture so it keeps its height.
                val sideBySide = maxWidth > maxHeight && maxHeight < 480.dp
                val sideWidth = minOf(360.dp, maxWidth / 2)
                val list = state.drafts
                val draft = state.current
                Column(Modifier.fillMaxSize().imePadding()) {
                    EditorTopBar(
                        state = state,
                        cropping = cropDraft != null,
                        showActions = draft != null && cropDraft == null && !exporting,
                        closeEnabled = !exporting,
                        onClose = ::close,
                        onHistory = { selectedText = -1 },
                        onQualityChange = state::update
                    )
                    when {
                        exporting -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                            AttachmentProcessingProgress(
                                stringResource(R.string.attachment_processing_item, exportingIndex + 1, state.uris.size),
                                itemProgress
                            )
                            TextButton(onClick = { exportJob?.cancel() }) {
                                Text(stringResource(R.string.ui_cancel))
                            }
                        }
                        loadFailed -> Column(
                            Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(stringResource(R.string.attachment_preview_failed), color = MaterialTheme.colorScheme.error)
                            Button(onClick = onDismiss) { Text(stringResource(R.string.ui_close)) }
                        }
                        list == null || draft == null -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                            AttachmentProcessingProgress(stringResource(R.string.attachment_loading_preview), null)
                        }
                        else -> {
                            val player = key(draft.uri) { if (draft.video) rememberAttachmentPlayer() else null }
                            // the preview plays the kept part only, once a drag on the trimmer has settled
                            LaunchedEffect(player, draft.trim) {
                                if (player == null) return@LaunchedEffect
                                if (player.mediaItemCount > 0) delay(200)
                                val kept = draft.trim
                                if (kept != null) player.setClip(draft.uri, kept) else player.preview(draft.uri, false)
                            }
                            LaunchedEffect(player, tool, cropDraft != null) {
                                if (tool != null || cropDraft != null) player?.pause()
                            }
                            val canvas: @Composable (Modifier, Boolean) -> Unit = { modifier, fullBleed ->
                                key(draft.uri) {
                                    EditorCanvas(
                                        draft, player, tool, cropDraft, selectedText, brush, ink, thickness,
                                        onCropChange = { cropDraft = it },
                                        onSelectText = { selectedText = it },
                                        onCommitMarks = { marks, previous -> state.applyMarks(marks, previous) },
                                        fullBleed = fullBleed,
                                        modifier = modifier
                                    )
                                }
                            }
                            val playback: @Composable () -> Unit = {
                                if (player != null && cropDraft == null && tool != EditorTool.DRAW) {
                                    AttachmentPlaybackControls(player, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                                }
                            }
                            val trimmer: @Composable () -> Unit = {
                                if (player != null && cropDraft == null && tool == null && draft.durationMs > 1000) {
                                    key(draft.uri) { EditorTrimmer(draft, player) { state.update(it) } }
                                }
                            }
                            val controls: @Composable ColumnScope.() -> Unit = {
                                val crop = cropDraft
                                if (crop != null) {
                                    CropActions(
                                        canReset = crop != CropFrame(),
                                        onReset = { cropDraft = CropFrame() },
                                        onCancel = { cropDraft = null },
                                        onApply = {
                                            state.update(draft.copy(crop = crop))
                                            cropDraft = null
                                        }
                                    )
                                } else {
                                    if (tool == EditorTool.DRAW) {
                                        DrawingControls(brush, { brush = it }, ink, { ink = it }, thickness, { thickness = it })
                                    }
                                    if (tool == EditorTool.TEXT) TextControls(
                                        state, selectedText,
                                        onEdit = { textTarget = it },
                                        onDeleted = { selectedText = -1 }
                                    )
                                    if (exportFailed) {
                                        Text(stringResource(R.string.attachment_export_failed), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.error)
                                    }
                                    if (tool == null) AttachmentSize(draft, Modifier.align(Alignment.CenterHorizontally))
                                    // the strip makes room for the tool controls while one is open
                                    if (list.size > 1 && tool == null) {
                                        AttachmentStrip(list, state.index, ::show)
                                    }
                                    if (tool == null && !draft.viewOnce && !statusMode) {
                                        CaptionField(
                                            draft.caption,
                                            { text -> state.current?.let { state.update(it.copy(caption = text)) } },
                                            Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (draft.viewOnce) {
                                        Text(
                                            stringResource(R.string.attachment_view_once),
                                            Modifier.align(Alignment.End).padding(horizontal = 16.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        EditorToolbar(tool, onRotate = state::rotate) { option, active ->
                                            tool = option.takeIf { active && option != EditorTool.CROP }
                                            if (option == EditorTool.CROP && active) cropDraft = draft.crop
                                            if (active && option == EditorTool.TEXT) {
                                                selectedText = draft.marks.indexOfLast { it is MediaMark.Text }
                                                if (selectedText < 0) textTarget = -1
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        if (!statusMode && allowViewOnce) ViewOnceToggle(draft.viewOnce) { state.update(draft.copy(viewOnce = it)) }
                                        BadgedBox(badge = {
                                            if (list.size > 1) Badge(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ) { Text("${list.size}") }
                                        }) {
                                            FilledIconButton(onClick = { send(list) }, modifier = Modifier.size(56.dp)) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Send,
                                                    stringResource(R.string.attachment_send_count, list.size)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (sideBySide) Row(Modifier.weight(1f)) {
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    canvas(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), false)
                                    playback()
                                    trimmer()
                                }
                                Column(
                                    Modifier.width(sideWidth).fillMaxHeight().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.Bottom,
                                    content = controls
                                )
                            } else if (draft.video) {
                                VideoEditorLayout(
                                    // a tool needs the whole frame clear of the controls
                                    overlaid = tool == null && cropDraft == null,
                                    canvas = canvas,
                                    top = { trimmer() },
                                    bottom = {
                                        playback()
                                        controls()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                canvas(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), false)
                                controls()
                            }
                        }
                    }
                }
            }
        }
        textTarget?.let { target ->
            key(target) {
                OverlayTextDialog(
                    existing = state.current?.marks?.getOrNull(target) as? MediaMark.Text,
                    onDismiss = { textTarget = null },
                    onConfirm = { text, font ->
                        val edit = state.current ?: return@OverlayTextDialog
                        val existing = edit.marks.getOrNull(target) as? MediaMark.Text
                        if (existing != null) {
                            state.applyMarks(edit.marks.toMutableList().apply {
                                this[target] = existing.copy(text = text, font = font)
                            })
                        } else {
                            val crop = edit.crop
                            val center = MediaPoint((crop.left + crop.right) / 2, (crop.top + crop.bottom) / 2)
                            selectedText = edit.marks.size
                            state.applyMarks(edit.marks + MediaMark.Text(text, center, ink, font = font))
                        }
                        textTarget = null
                    }
                )
            }
        }
        if (confirmDiscard) AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.attachment_discard_title)) },
            text = { Text(stringResource(R.string.attachment_discard_body)) },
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

/**
 * A video being edited. While [overlaid] it spans the whole width, with the controls lying over
 * its top and bottom; otherwise it fits between them.
 */
@Composable
private fun VideoEditorLayout(
    overlaid: Boolean,
    canvas: @Composable (Modifier, Boolean) -> Unit,
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier
) {
    var topHeight by remember { mutableIntStateOf(0) }
    var bottomHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val shade = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    Box(modifier.fillMaxWidth()) {
        // one canvas in both arrangements, so that the player keeps its picture
        canvas(
            if (overlaid) Modifier.fillMaxSize() else with(density) {
                Modifier.fillMaxSize().padding(
                    start = 8.dp, end = 8.dp, top = topHeight.toDp(), bottom = bottomHeight.toDp()
                )
            },
            overlaid
        )
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { topHeight = it.height }
                .background(if (overlaid) shade else Color.Transparent),
            content = top
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomHeight = it.height }
                .background(if (overlaid) shade else Color.Transparent),
            content = bottom
        )
    }
}

/** The filmstrip under a video: drag its ends to choose the part to send. */
@Composable
private fun EditorTrimmer(
    draft: AttachmentEdit,
    player: androidx.media3.exoplayer.ExoPlayer,
    onChange: (AttachmentEdit) -> Unit
) {
    var position by remember(player) { mutableLongStateOf(0L) }
    val start = draft.trim?.startMs ?: 0L
    LaunchedEffect(player, start) {
        while (true) {
            position = start + player.currentPosition
            delay(100)
        }
    }
    VideoTrimmer(
        uri = draft.uri.toString(), durationMs = draft.durationMs,
        clip = draft.trim ?: MediaClip(0L, draft.durationMs), maxMs = draft.durationMs, positionMs = position,
        onChange = { clip ->
            // the whole video is no trim at all, so that it can still be sent untouched
            onChange(draft.copy(trim = clip.takeUnless { it.startMs == 0L && it.lengthMs >= draft.durationMs }))
        },
        textColor = MaterialTheme.colorScheme.onSurface,
        // clear of the screen edges, where a drag would be taken for the back gesture
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
    )
}

/** What the shown item weighs, and after editing, roughly what will be sent. */
@Composable
private fun AttachmentSize(draft: AttachmentEdit, modifier: Modifier = Modifier) {
    if (draft.bytes <= 0) return
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val estimate = estimatedBytes(draft)
    Text(
        when {
            draft.unchanged -> size(draft.bytes)
            estimate != null -> stringResource(R.string.attachment_size_estimate, size(estimate), size(draft.bytes))
            else -> stringResource(R.string.attachment_size_original, size(draft.bytes))
        },
        modifier.padding(vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EditorTopBar(
    state: AttachmentEditorState,
    cropping: Boolean,
    showActions: Boolean,
    closeEnabled: Boolean,
    onClose: () -> Unit,
    onHistory: () -> Unit,
    onQualityChange: (AttachmentEdit) -> Unit
) {
    var qualityMenu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose, enabled = closeEnabled) {
            Icon(Icons.Filled.Close, stringResource(if (cropping) R.string.ui_cancel else R.string.ui_close))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                stringResource(if (cropping) R.string.attachment_crop else R.string.attachment_edit_short),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.drafts != null && state.uris.size > 1) {
                Text(
                    stringResource(R.string.attachment_edit_index, state.index + 1, state.uris.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val edit = state.current
        if (showActions && edit != null) {
            IconButton(onClick = { state.undo(); onHistory() }, enabled = state.canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.attachment_undo_mark))
            }
            IconButton(onClick = { state.redo(); onHistory() }, enabled = state.canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.attachment_redo_mark))
            }
            Box {
                IconButton(onClick = { qualityMenu = true }) {
                    Icon(
                        Icons.Filled.HighQuality,
                        stringResource(R.string.attachment_quality_value, stringResource(qualityLabel(edit.quality)))
                    )
                }
                DropdownMenu(expanded = qualityMenu, onDismissRequest = { qualityMenu = false }) {
                    AttachmentQuality.entries.forEach { quality ->
                        DropdownMenuItem(
                            text = { Text(stringResource(qualityLabel(quality))) },
                            trailingIcon = {
                                if (quality == edit.quality) {
                                    Icon(Icons.Filled.Check, stringResource(R.string.ui_selected))
                                }
                            },
                            onClick = {
                                onQualityChange(edit.copy(quality = quality))
                                qualityMenu = false
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Crop, rotate, draw and text, as one floating pill; the open tool is filled. */
@Composable
private fun EditorToolbar(tool: EditorTool?, onRotate: () -> Unit, onToggle: (EditorTool, Boolean) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(
                Triple(EditorTool.CROP, Icons.Filled.Crop, R.string.attachment_crop),
                Triple(EditorTool.DRAW, Icons.Filled.Edit, R.string.attachment_draw),
                Triple(EditorTool.TEXT, Icons.Filled.TextFields, R.string.attachment_text_tool)
            ).forEach { (option, icon, label) ->
                FilledIconToggleButton(
                    checked = tool == option,
                    onCheckedChange = { onToggle(option, it) },
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) { Icon(icon, stringResource(label)) }
                // turning happens at once, so it sits beside crop as a plain button
                if (option == EditorTool.CROP) IconButton(onClick = onRotate, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.RotateRight, stringResource(R.string.attachment_rotate),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun CropActions(canReset: Boolean, onReset: () -> Unit, onCancel: () -> Unit, onApply: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onReset, enabled = canReset) {
            Icon(Icons.Filled.RestartAlt, stringResource(R.string.attachment_reset_crop))
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text(stringResource(R.string.ui_cancel)) }
        Button(onClick = onApply, modifier = Modifier.heightIn(min = 56.dp)) {
            Icon(Icons.Filled.Check, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.attachment_apply_crop))
        }
    }
}

/** The items being sent: tap one to edit it. */
@Composable
private fun AttachmentStrip(items: List<AttachmentEdit>, selected: Int, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(selected) { listState.animateScrollToItem(selected) }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
            val current = index == selected
            val corner by animateDpAsState(
                if (current) Corner.Large else Corner.Tight, spatialNoBounce(), label = "strip-corner"
            )
            val shape = RoundedCornerShape(corner)
            val label = stringResource(
                R.string.attachment_preview_item,
                stringResource(if (item.video) R.string.ui_video else R.string.ui_photo),
                index + 1
            )
            Box(
                Modifier.size(56.dp).clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .selectable(selected = current, role = Role.Tab, onClick = { onSelect(index) })
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) {
                MediaThumbnail(item.uri, item.video, Modifier.matchParentSize().rotate(item.rotation.toFloat()))
                if (current) Box(Modifier.matchParentSize().border(3.dp, MaterialTheme.colorScheme.primary, shape))
                if (item.viewOnce) Box(
                    Modifier.size(28.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) { ViewOnceGlyph(opened = false) }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoTexture(player: androidx.media3.exoplayer.ExoPlayer, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> TextureView(context).also { player.setVideoTextureView(it) } },
        onRelease = { player.clearVideoTextureView(it) },
        update = {}
    )
}

private fun qualityLabel(quality: AttachmentQuality): Int = when (quality) {
    AttachmentQuality.ORIGINAL -> R.string.attachment_original
    AttachmentQuality.HIGH -> R.string.attachment_high_quality
    AttachmentQuality.STANDARD -> R.string.attachment_standard_quality
    AttachmentQuality.SMALL -> R.string.attachment_small_quality
}

@Composable
private fun TextControls(
    state: AttachmentEditorState,
    selectedText: Int,
    onEdit: (Int) -> Unit,
    onDeleted: () -> Unit
) {
    val edit = state.current ?: return
    val mark = edit.marks.getOrNull(selectedText) as? MediaMark.Text
    // The marks as they were when a slider drag began, so one drag is one undo step.
    var beforeSlide by remember(state.index, selectedText) { mutableStateOf<List<MediaMark>?>(null) }

    fun replace(updated: MediaMark.Text) =
        edit.marks.toMutableList().apply { this[selectedText] = updated }
    fun slide(updated: MediaMark.Text) {
        if (beforeSlide == null) beforeSlide = edit.marks
        state.update(edit.copy(marks = replace(updated)))
    }
    fun endSlide() {
        beforeSlide?.let { state.applyMarks(state.current?.marks.orEmpty(), it) }
        beforeSlide = null
    }

    Surface(
        modifier = Modifier.padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 208.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { onEdit(-1) }) { Text(stringResource(R.string.attachment_text)) }
                Spacer(Modifier.weight(1f))
                if (mark != null) {
                    IconButton(onClick = { onEdit(selectedText) }) {
                        Icon(Icons.Filled.Edit, stringResource(R.string.attachment_change_text))
                    }
                    IconButton(onClick = {
                        state.applyMarks(edit.marks.filterIndexed { index, _ -> index != selectedText })
                        onDeleted()
                    }) { Icon(Icons.Filled.Delete, stringResource(R.string.attachment_delete_text)) }
                }
            }
            if (mark != null) {
                InkChoices(mark.color, { color -> state.applyMarks(replace(mark.copy(color = color))) })
                FontChoices(mark.font) { font -> state.applyMarks(replace(mark.copy(font = font))) }
                EditorSlider(R.string.attachment_text_size, mark.size, 0.015f..0.6f, ::endSlide) {
                    slide(mark.copy(size = it))
                }
                // Sliders are the alternative to dragging the text on the picture.
                EditorSlider(R.string.attachment_horizontal_position, mark.at.x, onFinished = ::endSlide) {
                    slide(mark.copy(at = mark.at.copy(x = it)))
                }
                EditorSlider(R.string.attachment_vertical_position, mark.at.y, onFinished = ::endSlide) {
                    slide(mark.copy(at = mark.at.copy(y = it)))
                }
            }
        }
    }
}

@Composable
private fun OverlayTextDialog(
    existing: MediaMark.Text?,
    onDismiss: () -> Unit,
    onConfirm: (String, OverlayFont) -> Unit
) {
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    var font by rememberSaveable { mutableStateOf(existing?.font ?: OverlayFont.BOLD) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.attachment_text else R.string.attachment_change_text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it.take(160) }, singleLine = true,
                    modifier = Modifier.focusRequester(focus),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily(font.typeface)),
                    label = { Text(stringResource(R.string.attachment_overlay_text)) })
                LaunchedEffect(Unit) { focus.requestFocus() }
                FontChoices(font) { font = it }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim(), font) }) {
                Text(stringResource(if (existing == null) R.string.attachment_add else R.string.ui_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}

@Composable
private fun FontChoices(selected: OverlayFont, onSelect: (OverlayFont) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OverlayFont.entries.forEach { font ->
            val label = when (font) {
                OverlayFont.BOLD -> R.string.attachment_font_bold
                OverlayFont.CLASSIC -> R.string.attachment_font_classic
                OverlayFont.ITALIC -> R.string.attachment_font_italic
                OverlayFont.MONO -> R.string.attachment_font_mono
                OverlayFont.CONDENSED -> R.string.attachment_font_condensed
                OverlayFont.SCRIPT -> R.string.attachment_font_script
            }
            FilterChip(font == selected, { onSelect(font) }, label = {
                Text(stringResource(label), fontFamily = FontFamily(font.typeface))
            })
        }
    }
}

@Composable
private fun EditorSlider(
    labelId: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit
) {
    val label = stringResource(labelId)
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(
        value, onChange, valueRange = range, onValueChangeFinished = onFinished,
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@Composable
private fun DrawingControls(
    brush: Brush,
    onBrush: (Brush) -> Unit,
    ink: Int,
    onInk: (Int) -> Unit,
    thickness: Float,
    onThickness: (Float) -> Unit
) {
    val widthLabel = stringResource(R.string.attachment_brush_width)
    Surface(
        modifier = Modifier.padding(horizontal = 12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            ConnectedChoiceRow(
                options = listOf(
                    ChoiceOption(stringResource(R.string.attachment_pen)),
                    ChoiceOption(stringResource(R.string.attachment_highlighter)),
                    ChoiceOption(stringResource(R.string.attachment_eraser))
                ),
                selectedIndex = brush.ordinal,
                onSelect = { onBrush(Brush.entries[it]) }
            )
            InkChoices(ink, onInk, enabled = brush != Brush.ERASER)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // shows the chosen width at the size it will draw
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size((thickness * 190).dp.coerceIn(3.dp, 20.dp)).clip(CircleShape).background(
                            if (brush == Brush.ERASER) MaterialTheme.colorScheme.outline else Color(brush.color(ink))
                        ).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
                Slider(
                    thickness, onThickness, valueRange = 0.003f..0.1f,
                    modifier = Modifier.weight(1f).semantics { contentDescription = widthLabel }
                )
            }
        }
    }
}

private fun Brush.color(ink: Int): Int =
    if (this == Brush.HIGHLIGHTER) (ink and 0x00ffffff) or 0x65000000 else ink

@Composable
private fun InkChoices(selected: Int, onSelect: (Int) -> Unit, enabled: Boolean = true) {
    val colors = listOf(
        android.graphics.Color.WHITE to R.string.attachment_ink_white,
        android.graphics.Color.BLACK to R.string.attachment_ink_black,
        0xffef5350.toInt() to R.string.attachment_ink_red,
        0xffffca28.toInt() to R.string.attachment_ink_yellow,
        0xff42a5f5.toInt() to R.string.attachment_ink_blue,
        0xff66bb6a.toInt() to R.string.attachment_ink_green
    )
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        colors.forEach { (color, label) ->
            val name = stringResource(label)
            val border = if (selected == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            IconToggleButton(
                checked = selected == color,
                enabled = enabled,
                onCheckedChange = { onSelect(color) },
                modifier = Modifier.size(48.dp).semantics { contentDescription = name }
            ) {
                Box(Modifier.size(32.dp).border(if (selected == color) 2.dp else 1.dp, border, CircleShape)
                    .padding(4.dp).clip(CircleShape).background(Color(color)))
            }
        }
    }
}

@Composable
private fun EditorCanvas(
    edit: AttachmentEdit,
    player: androidx.media3.exoplayer.ExoPlayer?,
    tool: EditorTool?,
    cropDraft: CropFrame?,
    selectedText: Int,
    brush: Brush,
    ink: Int,
    thickness: Float,
    onCropChange: (CropFrame) -> Unit,
    onSelectText: (Int) -> Unit,
    onCommitMarks: (List<MediaMark>, List<MediaMark>) -> Unit,
    /** Edge to edge on black, for a video that fills the screen behind the controls. */
    fullBleed: Boolean,
    modifier: Modifier
) {
    val current by rememberUpdatedState(edit)
    val applyMarks by rememberUpdatedState(onCommitMarks)
    val selectText by rememberUpdatedState(onSelectText)
    val activeText by rememberUpdatedState(selectedText)
    var draftMarks by remember { mutableStateOf<List<MediaMark>?>(null) }
    val outline = MaterialTheme.colorScheme.inverseOnSurface
    val markerColor = MaterialTheme.colorScheme.primary
    val frame = if (cropDraft == null) edit.crop else CropFrame()
    val ratio = (edit.size.width * frame.width) / (edit.size.height * frame.height)
    // photos can be zoomed into; cropping needs the whole picture, so it starts and ends unzoomed
    val zoom = rememberEditorZoomState()
    val zoomable = player == null && cropDraft == null
    LaunchedEffect(cropDraft != null, edit.crop, edit.rotation) { zoom.reset() }
    val zoomIn = stringResource(R.string.attachment_zoom_in)
    val zoomOut = stringResource(R.string.attachment_zoom_reset)
    BoxWithConstraints(
        modifier.clip(
            when {
                fullBleed -> RectangleShape
                cropDraft != null -> MaterialTheme.shapes.small
                else -> MaterialTheme.shapes.medium
            }
        ).background(if (fullBleed) Color.Black else MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
                if (!zoomable) Modifier else Modifier.editorZoomGestures(zoom, oneFinger = tool == null)
                    .semantics {
                        // for those who cannot pinch
                        customActions = listOf(
                            CustomAccessibilityAction(zoomIn) { zoom.zoomTo(zoom.value.scale * 2f); true },
                            CustomAccessibilityAction(zoomOut) { zoom.zoomTo(1f); true }
                        )
                    }
            ),
        contentAlignment = Alignment.Center
    ) {
        val isCropping = cropDraft != null
        val gutter = if (isCropping) minOf(14.dp, maxWidth / 6, maxHeight / 6) else 0.dp
        val width = minOf(maxWidth - gutter * 2, (maxHeight - gutter * 2) * ratio)
        Box(
            Modifier.size(width + gutter * 2, width / ratio + gutter * 2)
                .onSizeChanged { zoom.content = it.toSize() }
                // the tools sit inside this layer, so touches reach them in the picture's own place
                .graphicsLayer {
                    val shown = zoom.value
                    scaleX = shown.scale
                    scaleY = shown.scale
                    translationX = shown.offset.x
                    translationY = shown.offset.y
                }
        ) {
            Box(Modifier.matchParentSize().padding(gutter).clipToBounds()) {
                val source = Modifier.matchParentSize().graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f / frame.width
                    scaleY = 1f / frame.height
                    translationX = -frame.left * size.width * scaleX
                    translationY = -frame.top * size.height * scaleY
                }
                Box(source) {
                    val turned = Modifier.fillMaxSize().quarterTurned(edit.rotation)
                    if (player == null) {
                        // loaded larger than it is shown, so that it stays sharp when zoomed into
                        val context = LocalContext.current
                        val picture = remember(edit.uri, context) {
                            ImageRequest.Builder(context).data(edit.uri).size(ZOOMABLE_IMAGE_SIZE).build()
                        }
                        AsyncImage(picture, stringResource(R.string.ui_photo), turned, contentScale = ContentScale.FillBounds)
                    } else VideoTexture(player, turned)
                }
                Canvas(
                    Modifier.matchParentSize()
                        .pointerInput(tool, brush, ink, thickness, frame) {
                            if (tool != EditorTool.DRAW) return@pointerInput
                            val width = size.width
                            val height = size.height
                            if (width == 0 || height == 0) return@pointerInput
                            val sourceWidth = width / frame.width
                            val sourceHeight = height / frame.height
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val initialMarks = current.marks
                                val points = mutableListOf<MediaPoint>()
                                var visible = initialMarks

                                fun move(position: Offset) {
                                    val point = frame.sourcePoint(position, width, height)
                                    visible = if (brush == Brush.ERASER) {
                                        visible.eraseNear(point, sourceWidth, sourceHeight, thickness)
                                    } else {
                                        if (points.lastOrNull() != point) points.add(point)
                                        initialMarks + MediaMark.Stroke(points.toList(), brush.color(ink), thickness)
                                    }
                                    draftMarks = visible
                                }

                                try {
                                    move(down.position)
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (change.isConsumed) return@awaitEachGesture
                                        if (change.position != change.previousPosition) move(change.position)
                                        change.consume()
                                        if (!change.pressed) break
                                    }
                                    applyMarks(visible, initialMarks)
                                } finally {
                                    draftMarks = null
                                }
                            }
                        }
                        .pointerInput(tool, frame) {
                            if (tool != EditorTool.TEXT) return@pointerInput
                            detectTapGestures { at ->
                                val point = frame.sourcePoint(at, size.width, size.height)
                                selectText(current.marks.findTextAt(point, size.width / frame.width, size.height / frame.height))
                            }
                        }
                        .pointerInput(tool, frame) {
                            if (tool != EditorTool.TEXT) return@pointerInput
                            val width = size.width
                            val height = size.height
                            if (width == 0 || height == 0) return@pointerInput
                            val sourceWidth = width / frame.width
                            val sourceHeight = height / frame.height
                            var initialMarks = emptyList<MediaMark>()
                            var textIndex = -1
                            var resizingText = false
                            var delta = Offset.Zero
                            detectDragGestures(
                                onDragStart = { at ->
                                    initialMarks = current.marks
                                    delta = Offset.Zero
                                    val point = frame.sourcePoint(at, width, height)
                                    val selected = initialMarks.getOrNull(activeText) as? MediaMark.Text
                                    val handle = selected?.let { frame.sizeHandle(it.at, width.toFloat(), height.toFloat(), 30.dp.toPx()) }
                                    resizingText = handle != null && (at - handle).getDistance() <= 24.dp.toPx()
                                    textIndex = if (resizingText) activeText else
                                        initialMarks.findTextAt(point, sourceWidth, sourceHeight).takeIf { it >= 0 } ?: activeText
                                    selectText(textIndex)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    delta += amount
                                    val mark = initialMarks.getOrNull(textIndex) as? MediaMark.Text
                                    if (mark != null) {
                                        val updated = if (resizingText) {
                                            mark.copy(size = (mark.size - delta.y / minOf(sourceWidth, sourceHeight)).coerceIn(0.015f, 0.6f))
                                        } else {
                                            val x = (mark.at.x + delta.x / sourceWidth).coerceIn(frame.left, frame.right)
                                            val y = (mark.at.y + delta.y / sourceHeight).coerceIn(frame.top, frame.bottom)
                                            mark.copy(at = MediaPoint(x, y))
                                        }
                                        draftMarks = initialMarks.toMutableList().apply { this[textIndex] = updated }
                                    }
                                },
                                onDragEnd = {
                                    draftMarks?.let { applyMarks(it, initialMarks) }
                                    draftMarks = null
                                },
                                onDragCancel = { draftMarks = null }
                            )
                        }
                ) {
                    val marks = draftMarks ?: edit.marks
                    val origin = frame.screenPoint(MediaPoint(0f, 0f), size.width, size.height)
                    drawIntoCanvas {
                        drawMediaMarks(it.nativeCanvas, RectF(
                            origin.x, origin.y, origin.x + size.width / frame.width, origin.y + size.height / frame.height
                        ), marks)
                    }
                    if (tool == EditorTool.TEXT) {
                        (marks.getOrNull(selectedText) as? MediaMark.Text)?.let { mark ->
                            val at = frame.screenPoint(mark.at, size.width, size.height)
                            drawCircle(outline, 10.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                            val handle = frame.sizeHandle(mark.at, size.width, size.height, 30.dp.toPx())
                            drawLine(outline, at, handle, 1.dp.toPx())
                            drawCircle(markerColor, 9.dp.toPx(), handle)
                            drawCircle(outline, 9.dp.toPx(), handle, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
            if (cropDraft != null) {
                CropOverlay(
                    frame = cropDraft,
                    gutter = gutter,
                    interactive = true,
                    modifier = Modifier.matchParentSize(),
                    onChange = onCropChange
                )
            }
        }
        if (zoomable) ZoomReset(zoom, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

/**
 * Fills the space with content turned by [degrees], a multiple of 90: on its side, the content is
 * laid out with width and height swapped, so that it fits exactly once turned.
 */
private fun Modifier.quarterTurned(degrees: Int) = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val sideways = degrees % 180 != 0
    val content = measurable.measure(
        Constraints.fixed(if (sideways) height else width, if (sideways) width else height)
    )
    layout(width, height) {
        content.placeWithLayer((width - content.width) / 2, (height - content.height) / 2) {
            rotationZ = degrees.toFloat()
        }
    }
}

/** The longest side a photo is loaded at in the editor. */
private const val ZOOMABLE_IMAGE_SIZE = 4096

/** While zoomed in: how far, and a tap to see the whole picture again. */
@Composable
private fun ZoomReset(zoom: EditorZoomState, modifier: Modifier = Modifier) {
    val zoomed by remember(zoom) { derivedStateOf { zoom.value.zoomed } }
    if (!zoomed) return
    val label = stringResource(R.string.attachment_zoom_reset)
    FilledTonalButton(
        onClick = { zoom.zoomTo(1f) },
        modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = label }
    ) { Text(stringResource(R.string.camera_zoom_value, zoomText(zoom.value.scale))) }
}

private fun CropFrame.screenPoint(at: MediaPoint, widthPx: Float, heightPx: Float) =
    Offset((at.x - left) * widthPx / width, (at.y - top) * heightPx / height)

private fun CropFrame.sourcePoint(at: Offset, widthPx: Int, heightPx: Int) =
    MediaPoint(left + (at.x / widthPx).coerceIn(0f, 1f) * width, top + (at.y / heightPx).coerceIn(0f, 1f) * height)

private fun CropFrame.sizeHandle(at: MediaPoint, widthPx: Float, heightPx: Float, distance: Float): Offset {
    val position = screenPoint(at, widthPx, heightPx)
    return position.copy(x = if (position.x + distance <= widthPx) position.x + distance else maxOf(0f, position.x - distance))
}

private fun List<MediaMark>.findTextAt(at: MediaPoint, width: Float, height: Float): Int {
    val scale = minOf(width, height)
    return indexOfLast { mark ->
        if (mark !is MediaMark.Text) return@indexOfLast false
        val size = scale * mark.size
        val x = kotlin.math.abs(mark.at.x - at.x) * width
        val y = kotlin.math.abs(mark.at.y - at.y) * height
        x <= maxOf(20f, size * mark.text.length * 0.3f) && y <= maxOf(20f, size / 2)
    }
}

private fun List<MediaMark>.eraseNear(at: MediaPoint, width: Float, height: Float, thickness: Float): List<MediaMark> {
    fun pixels(point: MediaPoint) = Offset(point.x * width, point.y * height)
    val target = pixels(at)
    return filterNot { mark ->
        if (mark !is MediaMark.Stroke) return@filterNot false
        val radius = minOf(width, height) * (thickness + mark.width) / 2 + 6
        mark.points.withIndex().any { (index, point) ->
            val start = pixels(point)
            val end = pixels(mark.points.getOrElse(index + 1) { point })
            val segment = end - start
            val relative = target - start
            val length = segment.getDistanceSquared()
            val fraction = if (length == 0f) 0f else
                ((relative.x * segment.x + relative.y * segment.y) / length).coerceIn(0f, 1f)
            (target - (start + segment * fraction)).getDistanceSquared() <= radius * radius
        }
    }
}

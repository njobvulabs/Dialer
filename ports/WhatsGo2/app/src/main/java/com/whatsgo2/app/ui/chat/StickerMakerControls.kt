package com.whatsgo2.app.ui.chat

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.CropFrame
import com.whatsgo2.app.data.media.MediaClip
import com.whatsgo2.app.data.media.STICKER_CLIP_MIN_MS
import com.whatsgo2.app.data.media.STICKER_FPS_RANGE
import com.whatsgo2.app.data.media.STICKER_QUALITY_RANGE
import com.whatsgo2.app.data.media.StickerFont
import com.whatsgo2.app.data.media.StickerKind
import com.whatsgo2.app.data.media.StickerShape
import com.whatsgo2.app.data.media.StickerSource
import com.whatsgo2.app.data.media.StickerTags
import com.whatsgo2.app.data.media.StickerText
import com.whatsgo2.app.data.media.centeredSquare
import com.whatsgo2.app.data.media.fitClip
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun Hint(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SectionLabel(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun LabelledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@Composable
internal fun CropOptions(state: StickerMakerState) {
    val (width, height) = state.orientedSize
    val square = remember(width, height) { centeredSquare(width, height) }
    ChipRow {
        FilterChip(
            selected = state.crop == CropFrame(), onClick = { state.crop = CropFrame() },
            label = { Text(stringResource(R.string.attachment_original)) }
        )
        FilterChip(
            selected = state.crop == square, onClick = { state.crop = square },
            label = { Text(stringResource(R.string.attachment_square)) }
        )
        AssistChip(
            onClick = state::turn, label = { Text(stringResource(R.string.sticker_rotate)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, null, Modifier.size(18.dp)) }
        )
        AssistChip(
            onClick = state::mirror, label = { Text(stringResource(R.string.sticker_flip)) },
            leadingIcon = { Icon(Icons.Filled.Flip, null, Modifier.size(18.dp)) }
        )
    }
    Hint(R.string.sticker_crop_hint)
    SectionLabel(R.string.sticker_shape)
    ChipRow {
        StickerShape.entries.forEach { shape ->
            val label = when (shape) {
                StickerShape.ORIGINAL -> R.string.attachment_original
                StickerShape.ROUNDED -> R.string.sticker_shape_rounded
                StickerShape.CIRCLE -> R.string.sticker_shape_circle
            }
            FilterChip(state.shape == shape, { state.shape = shape }, label = { Text(stringResource(label)) })
        }
        FilterChip(state.border, { state.border = !state.border },
            label = { Text(stringResource(R.string.sticker_border)) })
    }
    if (state.border && state.source?.moving == true) Hint(R.string.sticker_border_note)
}

private val TEXT_COLORS = listOf(
    0xffffffff, 0xff000000, 0xffef5350, 0xffff8a00, 0xffffd600, 0xff66bb6a,
    0xff26c6da, 0xff42a5f5, 0xff7e57c2, 0xffec407a, 0xff8d6e63, 0xff9e9e9e
).map { it.toInt() }

private val BACKGROUND_COLORS = listOf(0x99000000.toInt(), 0xccffffff.toInt()) + TEXT_COLORS

@Composable
private fun Swatches(label: Int, selected: Int, colors: List<Int>, allowNone: Boolean, onSelect: (Int) -> Unit) {
    SectionLabel(label)
    val name = stringResource(label)
    ChipRow {
        val offered = if (allowNone) listOf(0) + colors else colors
        offered.forEachIndexed { index, color ->
            val chosen = color == selected
            val description = if (color == 0) "$name, ${stringResource(R.string.sticker_color_none)}"
            else stringResource(R.string.sticker_color_option, name, index + if (allowNone) 0 else 1)
            val edge = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(color) }
                    .semantics { contentDescription = description }
                    .border(if (chosen) 3.dp else 1.dp, edge, CircleShape)
                    .padding(5.dp).clip(CircleShape).background(Color(color)),
                contentAlignment = Alignment.Center
            ) {
                if (color == 0) Icon(Icons.Filled.Block, null)
            }
        }
    }
}

private fun hueOf(color: Int): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }[0]

@Composable
internal fun TextOptions(state: StickerMakerState, onType: (Int) -> Unit) {
    var pickingEmoji by remember { mutableStateOf(false) }
    val top = stringResource(R.string.sticker_meme_top)
    val bottom = stringResource(R.string.sticker_meme_bottom)
    ChipRow {
        AssistChip(
            onClick = { onType(-1) }, label = { Text(stringResource(R.string.sticker_add_text)) },
            leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) }
        )
        AssistChip(onClick = { pickingEmoji = true }, label = { Text(stringResource(R.string.sticker_add_emoji)) })
        AssistChip(
            onClick = {
                val caption = StickerText(top, y = 0.13f, size = 0.14f, capitals = true)
                state.addText(caption, caption.copy(text = bottom, y = 0.87f))
            },
            label = { Text(stringResource(R.string.sticker_add_meme)) }
        )
    }
    if (pickingEmoji) AlertDialog(
        onDismissRequest = { pickingEmoji = false },
        title = { Text(stringResource(R.string.sticker_add_emoji)) },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.heightIn(max = 320.dp)) {
                items(EMOJIS) { emoji ->
                    Box(
                        Modifier.size(48.dp).clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.Button, onClickLabel = emoji) {
                                pickingEmoji = false
                                state.addText(StickerText(emoji, size = 0.3f, font = StickerFont.BOLD, outline = 0))
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(emoji, fontSize = 26.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { pickingEmoji = false }) { Text(stringResource(R.string.ui_cancel)) }
        }
    )
    if (state.texts.isEmpty()) return
    Hint(R.string.sticker_text_hint)
    // picking from the list is the alternative to tapping the text on the picture
    ChipRow {
        state.texts.forEachIndexed { index, mark ->
            val description = stringResource(R.string.sticker_text_label, index + 1, mark.text)
            FilterChip(
                selected = index == state.selectedText,
                onClick = { state.selectedText = index },
                modifier = Modifier.semantics { contentDescription = description },
                label = { Text(mark.shown.replace('\n', ' ').take(14), maxLines = 1) }
            )
        }
    }
    val index = state.selectedText
    val mark = state.texts.getOrNull(index) ?: return
    fun change(changed: StickerText) = state.changeText(index, changed)
    Row {
        IconButton(onClick = { onType(index) }) {
            Icon(Icons.Filled.Edit, stringResource(R.string.attachment_change_text))
        }
        IconButton(onClick = {
            state.addText(mark.copy(x = (mark.x + 0.05f).coerceAtMost(1f), y = (mark.y + 0.08f).coerceAtMost(1f)))
        }) { Icon(Icons.Filled.ContentCopy, stringResource(R.string.sticker_duplicate_text)) }
        IconButton(onClick = { state.removeText(index) }) {
            Icon(Icons.Filled.Delete, stringResource(R.string.attachment_delete_text))
        }
    }
    SectionLabel(R.string.sticker_font)
    val context = LocalContext.current
    ChipRow {
        StickerFont.entries.forEach { font ->
            val family = remember(font) { FontFamily(font.typeface(context)) }
            FilterChip(
                mark.font == font, { change(mark.copy(font = font)) },
                label = { Text(stringResource(font.label), fontFamily = family) }
            )
        }
    }
    ChipRow {
        FilterChip(mark.capitals, { change(mark.copy(capitals = !mark.capitals)) },
            label = { Text(stringResource(R.string.sticker_capitals)) })
        FilterChip(mark.shadow, { change(mark.copy(shadow = !mark.shadow)) },
            label = { Text(stringResource(R.string.sticker_shadow)) })
    }
    Swatches(R.string.sticker_text_color, mark.color, TEXT_COLORS, allowNone = false) { change(mark.copy(color = it)) }
    LabelledSlider(stringResource(R.string.sticker_custom_hue), hueOf(mark.color), 0f..360f) {
        change(mark.copy(color = android.graphics.Color.HSVToColor(floatArrayOf(it, 0.85f, 1f))))
    }
    Swatches(R.string.sticker_outline_color, mark.outline, TEXT_COLORS, allowNone = true) {
        change(mark.copy(outline = it))
    }
    if (mark.outline != 0) LabelledSlider(
        stringResource(R.string.sticker_outline_width), mark.outlineWidth, 0.04f..0.35f
    ) { change(mark.copy(outlineWidth = it)) }
    Swatches(R.string.sticker_background_color, mark.background, BACKGROUND_COLORS, allowNone = true) {
        change(mark.copy(background = it))
    }
    LabelledSlider(stringResource(R.string.attachment_text_size), mark.size, TEXT_SIZES) { change(mark.copy(size = it)) }
    LabelledSlider(stringResource(R.string.sticker_text_turn), mark.rotation, -180f..180f) {
        change(mark.copy(rotation = it))
    }
    // sliders are the alternative to dragging the text on the picture
    LabelledSlider(stringResource(R.string.attachment_horizontal_position), mark.x, 0f..1f) { change(mark.copy(x = it)) }
    LabelledSlider(stringResource(R.string.attachment_vertical_position), mark.y, 0f..1f) { change(mark.copy(y = it)) }
}

private const val TEXT_LENGTH = 160

@Composable
internal fun StickerTextDialog(existing: StickerText?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (existing == null) R.string.sticker_add_text else R.string.attachment_change_text))
        },
        text = {
            OutlinedTextField(
                text, { text = it.take(TEXT_LENGTH) }, Modifier.fillMaxWidth().focusRequester(focus),
                maxLines = 5, label = { Text(stringResource(R.string.attachment_overlay_text)) }
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) {
                Text(stringResource(if (existing == null) R.string.attachment_add else R.string.ui_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}

private fun clipTime(ms: Long): String = "%d:%04.1f".format(ms / 60_000, ms % 60_000 / 1000f)

/** Picks a part of a video or sound: where it starts and how long it lasts, up to [limitMs]. */
@Composable
internal fun ClipControls(durationMs: Long, clip: MediaClip, limitMs: Long, onChange: (MediaClip) -> Unit) {
    val longest = minOf(limitMs, durationMs)
    val shortest = minOf(STICKER_CLIP_MIN_MS, longest)
    val latestStart = (durationMs - clip.lengthMs).coerceAtLeast(0L)
    fun fit(start: Long, length: Long) = onChange(fitClip(start, length, durationMs, limitMs))
    val startLabel = stringResource(R.string.sticker_start)
    val lengthLabel = stringResource(R.string.sticker_length)
    Text(
        stringResource(
            R.string.sticker_clip_summary,
            clipTime(clip.startMs), clipTime(clip.endMs), "%.1f".format(clip.lengthMs / 1000f)
        ),
        style = MaterialTheme.typography.titleSmall
    )
    Text(startLabel, style = MaterialTheme.typography.labelMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        // the buttons make fine adjustments that a slider over a long file can't
        IconButton(onClick = { fit(clip.startMs - 100, clip.lengthMs) }, enabled = clip.startMs > 0) {
            Icon(Icons.Filled.Remove, stringResource(R.string.sticker_start_earlier))
        }
        Slider(
            value = clip.startMs.toFloat(),
            onValueChange = { fit(it.roundToLong(), clip.lengthMs) },
            valueRange = 0f..latestStart.coerceAtLeast(1L).toFloat(),
            enabled = latestStart > 0,
            modifier = Modifier.weight(1f).semantics { contentDescription = startLabel }
        )
        IconButton(onClick = { fit(clip.startMs + 100, clip.lengthMs) }, enabled = clip.startMs < latestStart) {
            Icon(Icons.Filled.Add, stringResource(R.string.sticker_start_later))
        }
    }
    Text(lengthLabel, style = MaterialTheme.typography.labelMedium)
    Slider(
        value = clip.lengthMs.toFloat(),
        // the very end of the slider is the whole length, which need not be a round number
        onValueChange = {
            fit(clip.startMs, if (it >= longest - 50) longest else (it / 100).roundToLong() * 100)
        },
        valueRange = shortest.toFloat()..longest.coerceAtLeast(shortest + 1).toFloat(),
        enabled = longest > shortest,
        modifier = Modifier.semantics { contentDescription = lengthLabel }
    )
}

@Composable
internal fun SoundOptions(state: StickerMakerState, source: StickerSource, onPickFile: () -> Unit) {
    // cutting or converting sound needs Android 10; a sticker's own sound can be kept on any version
    val canConvert = Build.VERSION.SDK_INT >= 29
    val choices = listOfNotNull(
        SoundChoice.NONE,
        SoundChoice.ORIGINAL.takeIf { state.originalSound != null },
        SoundChoice.VIDEO.takeIf { canConvert && source.hasSound },
        SoundChoice.FILE.takeIf { canConvert }
    )
    if (choices.size > 1) ConnectedChoiceRow(
        options = choices.map {
            ChoiceOption(
                stringResource(
                    when (it) {
                        SoundChoice.NONE -> R.string.sticker_sound_none
                        SoundChoice.ORIGINAL -> R.string.sticker_sound_current
                        SoundChoice.VIDEO -> R.string.sticker_sound_video
                        SoundChoice.FILE -> R.string.sticker_sound_file
                    }
                )
            )
        },
        selectedIndex = choices.indexOf(state.soundChoice),
        onSelect = {
            state.chooseSound(choices[it])
            if (choices[it] == SoundChoice.FILE && state.soundFile == null) onPickFile()
        }
    )
    if (!canConvert) Hint(R.string.sticker_sound_needs_android_10)
    if (state.soundChoice == SoundChoice.NONE) Hint(R.string.sticker_sound_none_note)
    if (state.soundChoice == SoundChoice.FILE) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.AudioFile, null)
            Text(
                state.soundFile?.name.orEmpty(), Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onPickFile) { Text(stringResource(R.string.sticker_choose_sound)) }
        }
    }
    if (state.soundChoice == SoundChoice.VIDEO) {
        FilterChip(
            selected = state.matchPicture,
            onClick = { state.matchSoundToPicture(!state.matchPicture) },
            label = { Text(stringResource(R.string.sticker_sound_match)) }
        )
    }
    val origin = state.soundOrigin
    if (origin != null && canConvert) {
        ClipControls(origin.second, state.soundClip, state.soundLimit, state::trimSound)
    }
}

@Composable
internal fun DetailOptions(state: StickerMakerState, source: StickerSource, tags: StickerTags) {
    OutlinedTextField(
        tags.pack, { state.tags = tags.copy(pack = it.take(128)) }, Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.sticker_pack_name)) }, singleLine = true
    )
    OutlinedTextField(
        tags.author, { state.tags = tags.copy(author = it.take(128)) }, Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.sticker_author)) }, singleLine = true
    )
    OutlinedTextField(
        tags.emojis, { state.tags = tags.copy(emojis = it.take(32)) }, Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.sticker_emojis)) }, singleLine = true,
        supportingText = { Text(stringResource(R.string.sticker_emojis_hint)) }
    )
    if (source.gif) Hint(R.string.sticker_gif_still)
    if (source.moving) {
        IntSlider(stringResource(R.string.sticker_quality, state.quality), state.quality, STICKER_QUALITY_RANGE) {
            state.quality = it
        }
        IntSlider(stringResource(R.string.sticker_frame_rate, state.fps), state.fps, STICKER_FPS_RANGE) {
            state.fps = it
        }
        if (source.kind == StickerKind.ANIMATED) Hint(R.string.sticker_motion_hint)
        Hint(R.string.sticker_compression_hint)
    }
}

@Composable
private fun IntSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    LabelledSlider(label, value.toFloat(), range.first.toFloat()..range.last.toFloat()) { onChange(it.roundToInt()) }
}

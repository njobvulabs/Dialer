package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.db.StickerEntity
import com.whatsgo2.app.data.media.StickerTags
import com.whatsgo2.app.ui.chat.models.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

private fun JSONObject.text(key: String): String? = optString(key).takeIf { it.isNotBlank() && it != "null" }

/** The pack name, author and emojis a sticker carries, or null if it carries none of them. */
internal fun stickerOwnTags(path: String): StickerTags? {
    val json = stickerExifJson(path) ?: return null
    val pack = json.text("sticker-pack-name")
    val author = json.text("sticker-pack-publisher")
    val list = json.optJSONArray("emojis")
    val emojis = (0 until (list?.length() ?: 0)).mapNotNull { list?.optString(it)?.takeIf(String::isNotBlank) }
    if (pack == null && author == null && emojis.isEmpty()) return null
    return StickerTags(pack.orEmpty(), author.orEmpty(), emojis.joinToString(" "))
}

/** The pack name and author, for display. */
internal fun stickerMetadata(path: String): Map<String, String> {
    val json = stickerExifJson(path) ?: return emptyMap()
    return listOf("sticker-pack-name", "sticker-pack-publisher")
        .mapNotNull { key -> json.text(key)?.let { key to it } }
        .toMap()
}

/** Reads the WhatsApp JSON in the WebP EXIF chunk without loading the image into memory. */
private fun stickerExifJson(path: String): JSONObject? = runCatching {
    RandomAccessFile(File(path), "r").use { file ->
        if (file.length() < 12 || file.readInt() != 0x52494646) return null
        file.skipBytes(4)
        if (file.readInt() != 0x57454250) return null
        while (file.filePointer + 8 <= file.length()) {
            val chunk = file.readInt()
            val size = Integer.reverseBytes(file.readInt()).toLong() and 0xffffffffL
            val start = file.filePointer
            if (size > file.length() - start) break
            if (chunk == 0x45584946 && size <= 1024 * 1024) {
                val bytes = ByteArray(size.toInt())
                file.readFully(bytes)
                // a lone brace byte can occur in the binary header before the JSON
                val jsonStart = (0 until bytes.size - 1).firstOrNull {
                    bytes[it] == '{'.code.toByte() && bytes[it + 1] == '"'.code.toByte()
                } ?: return null
                return JSONObject(String(bytes, jsonStart, bytes.size - jsonStart, Charsets.UTF_8).trimEnd('\u0000'))
            }
            file.seek(start + size + (size and 1L))
        }
        null
    }
}.getOrNull()

/** Details of a sticker in a message bubble. */
@Composable
internal fun StickerMessageSheet(message: ChatMessage, favorites: List<StickerEntity>, onDismiss: () -> Unit,
    onFavorite: () -> Unit, onEdit: () -> Unit, onPlaySound: () -> Unit, onClose: () -> Unit) {
    DisposableEffect(message.messageId) { onDispose { onClose() } }
    val media = message.media ?: return
    val path = media.urlOrPath.takeIf { media.isDownloaded && it.isNotBlank() }
    val favorite = favorites.any { sticker ->
        (media.fileEncSha256?.isNotEmpty() == true && sticker.fileEncSha256.contentEquals(media.fileEncSha256)) ||
            (path != null && sticker.localPath == path)
    }
    StickerDetailsSheet(
        path = path,
        soundId = message.messageId.takeIf { media.hasSound },
        onPlaySound = onPlaySound,
        onDismiss = onDismiss
    ) { close ->
        StickerSheetButton(
            label = if (favorite) R.string.sticker_remove_favorite else R.string.sticker_add_favorite,
            icon = if (favorite) Icons.Filled.Star else Icons.Filled.StarOutline,
            enabled = path != null,
            onClick = onFavorite
        )
        StickerSheetButton(R.string.sticker_edit, Icons.Filled.Edit, enabled = path != null) { close(onEdit) }
    }
}

/**
 * Bottom sheet with a sticker, its pack details, its sound and [actions].
 * An action that should close the sheet passes its work to `close`, which runs it once the sheet has slid away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerDetailsSheet(
    path: String?,
    soundId: String?,
    onPlaySound: () -> Unit,
    onDismiss: () -> Unit,
    actions: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            then()
            onDismiss()
        }
    }
    // same corners and container as the app's other sheets, with a state this sheet can slide away itself
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.sticker_details_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge
            )
            Surface(
                Modifier.padding(vertical = 8.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                StickerImage(path, Modifier.padding(16.dp).size(144.dp), restartKey = rememberStickerRun(soundId))
            }
            StickerPackDetails(path)
            if (soundId != null) StickerSoundButton(soundId, onPlaySound)
            actions(::close)
        }
    }
}

@Composable
private fun StickerPackDetails(path: String?) {
    val metadata by produceState<Map<String, String>?>(null, path) {
        value = if (path == null) emptyMap() else withContext(Dispatchers.IO) { stickerMetadata(path) }
    }
    val loaded = metadata
    when {
        path == null -> StickerNote(R.string.sticker_details_downloading)
        loaded == null -> CircularProgressIndicator(Modifier.size(24.dp))
        loaded.isEmpty() -> StickerNote(R.string.sticker_details_no_metadata)
        else -> {
            val rows = listOfNotNull(
                loaded["sticker-pack-name"]?.let { Triple(R.string.sticker_details_pack, it, Icons.Filled.Inventory2) },
                loaded["sticker-pack-publisher"]?.let { Triple(R.string.sticker_details_author, it, Icons.Filled.Person) }
            )
            // grouped rows: large corners outside, small ones where two rows meet
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEachIndexed { index, (label, value, icon) ->
                    StickerDetailRow(stringResource(label), value, icon, index == 0, index == rows.lastIndex)
                }
            }
        }
    }
}

@Composable
private fun StickerDetailRow(label: String, value: String, icon: ImageVector, first: Boolean, last: Boolean) {
    val top = if (first) 20.dp else 4.dp
    val bottom = if (last) 20.dp else 4.dp
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        ListItem(
            headlineContent = { Text(value) },
            overlineContent = { Text(label) },
            leadingContent = { Icon(icon, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
private fun StickerNote(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(bottom = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun StickerSoundButton(soundId: String, onClick: () -> Unit) {
    val playback = LocalVoicePlayer.current.state.collectAsStateWithLifecycle()
    val playing by remember(soundId) {
        derivedStateOf { playback.value.messageId == soundId && playback.value.playing }
    }
    FilledTonalButton(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (playing) R.string.sticker_pause_sound else R.string.sticker_play_sound))
    }
}

/** A full-width sheet action: filled for the main one, outlined for removal. */
@Composable
internal fun StickerSheetButton(label: Int, icon: ImageVector, enabled: Boolean = true, removes: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    val content: @Composable RowScope.() -> Unit = {
        Icon(icon, null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label))
    }
    if (removes) OutlinedButton(onClick, modifier, enabled = enabled, content = content)
    else Button(onClick, modifier, enabled = enabled, content = content)
}

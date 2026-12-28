package com.whatsgo2.app.ui.calls

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.Role
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.Avatar
import kotlinx.coroutines.delay

@Stable
class VoicemailPlayer(private val onHeard: (String) -> Unit) {
    var loadedId by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableIntStateOf(0)
        private set
    var duration by mutableIntStateOf(0)
        private set
    private var player: MediaPlayer? = null

    fun toggle(id: String, path: String) {
        val current = player
        if (loadedId == id && current != null) {
            if (current.isPlaying) current.pause() else current.start()
            playing = current.isPlaying
            return
        }
        release()
        val m = MediaPlayer()
        runCatching {
            m.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            m.setDataSource(path)
            m.prepare()
            m.setOnCompletionListener { playing = false; position = 0; it.seekTo(0) }
            m.start()
        }.onFailure { m.release(); return }
        player = m
        loadedId = id
        duration = m.duration
        playing = true
        onHeard(id)
    }

    fun tick() {
        player?.let { position = it.currentPosition; playing = it.isPlaying }
    }

    fun seek(ms: Int) {
        player?.seekTo(ms)
        position = ms
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        loadedId = null
        playing = false
        position = 0
        duration = 0
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VoicemailItem(
    row: VoicemailRow,
    player: VoicemailPlayer,
    showDate: Boolean,
    onCall: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onStartSelect: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val loaded = player.loadedId == row.callId
    val title = row.peerName.ifBlank { stringResource(R.string.ui_call_group) }
    val flags = DateUtils.FORMAT_SHOW_TIME or if (showDate) DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL else 0
    val detail = DateUtils.formatDateTime(context, row.createdAt, flags) + " · " +
        DateUtils.formatElapsedTime(row.durationSec.toLong())

    LaunchedEffect(loaded, player.playing) {
        while (loaded && player.playing) { player.tick(); delay(200) }
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(if (loaded) 28.dp else 20.dp))
            .background(if (selected || loaded) cs.secondaryContainer else cs.surface)
            .combinedClickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = { if (selecting) onToggleSelect() },
                onLongClick = { if (!selecting) onStartSelect() }
            )
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = if (loaded) 4.dp else 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                if (selecting) Box(
                    Modifier.size(52.dp).clip(CircleShape).background(if (selected) cs.primary else cs.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) Icon(Icons.Filled.Check, stringResource(R.string.ui_selected), tint = cs.onPrimary)
                } else Avatar(image = row.peerAvatar, size = 52.dp)
                if (!row.heard && !selecting) Box(
                    Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape).background(cs.primary)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (row.heard) FontWeight.SemiBold else FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (row.recording) Icons.Filled.GraphicEq else Icons.Filled.Voicemail, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!selecting) FilledIconButton(onClick = { player.toggle(row.callId, row.path) }, modifier = Modifier.size(48.dp)) {
                val on = loaded && player.playing
                Icon(
                    if (on) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    stringResource(if (on) R.string.voicemail_pause else R.string.voicemail_play)
                )
            }
        }
        if (loaded && !selecting) {
            Slider(
                value = player.position.toFloat(),
                onValueChange = { player.seek(it.toInt()) },
                valueRange = 0f..player.duration.coerceAtLeast(1).toFloat(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    DateUtils.formatElapsedTime((player.position / 1000).toLong()) + " / " +
                        DateUtils.formatElapsedTime((player.duration / 1000).toLong()),
                    style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer
                )
                Row {
                    IconButton(onClick = onCall) { Icon(Icons.Filled.Call, stringResource(R.string.ui_call_x_back, title)) }
                    IconButton(onClick = onDownload) { Icon(Icons.Filled.Download, stringResource(R.string.voicemail_download)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(R.string.voicemail_delete)) }
                }
            }
        }
    }
}

@Composable
internal fun VoicemailEmptyState() {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Voicemail, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.voicemail_empty_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.voicemail_empty_body),
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun rememberVoicemailDownload(): (VoicemailRow) -> Unit {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    var pending by androidx.compose.runtime.remember { mutableStateOf<VoicemailRow?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        val row = pending
        pending = null
        if (uri != null && row != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out -> File(row.path).inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            Toast.makeText(
                context, resources.getString(if (ok) R.string.voicemail_saved else R.string.voicemail_save_failed), Toast.LENGTH_SHORT
            ).show()
        }
    }
    return { row ->
        if (Build.VERSION.SDK_INT < 29) {
            pending = row
            picker.launch(voicemailFileName(row))
        } else scope.launch {
            val ok = exportVoicemail(context, row)
            Toast.makeText(
                context, resources.getString(if (ok) R.string.voicemail_saved_downloads else R.string.voicemail_save_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

private fun voicemailFileName(row: VoicemailRow): String {
    val who = row.peerName.ifBlank { if (row.recording) "call" else "voicemail" }.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifBlank { "call" }
    val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH-mm", java.util.Locale.US).format(java.util.Date(row.createdAt))
    return (if (row.recording) "Call recording " else "Voicemail ") + "$who $stamp.wav"
}

@androidx.annotation.RequiresApi(29)
private suspend fun exportVoicemail(context: Context, row: VoicemailRow): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, voicemailFileName(row))
            put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/WhatsGo2")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        resolver.openOutputStream(uri)?.use { out -> File(row.path).inputStream().use { it.copyTo(out) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        true
    }.getOrDefault(false)
}

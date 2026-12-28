package com.whatsgo2.app.ui.calls

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.CALL_RULE_OFF
import com.whatsgo2.app.core.CALL_VM_BEEP_KEY
import com.whatsgo2.app.core.CALL_VM_GREETING_REC_KEY
import com.whatsgo2.app.core.CALL_VM_SOURCE_KEY
import com.whatsgo2.app.core.CALL_VM_DELAY_KEY
import com.whatsgo2.app.core.CALL_VM_MAX_KEY
import com.whatsgo2.app.core.CALL_VM_RECORD_ANSWER
import com.whatsgo2.app.core.CALL_VM_RECORD_BEEP
import com.whatsgo2.app.core.CALL_VM_RECORD_KEY
import com.whatsgo2.app.core.CALL_VM_MODE_KEY
import com.whatsgo2.app.core.CALL_VM_TEXT_KEY
import com.whatsgo2.app.core.CALL_VM_USERS_KEY
import com.whatsgo2.app.core.call.VoicemailGreeting
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.GroupedItem
import kotlinx.coroutines.launch

private val delays = listOf(0, 5, 10, 20, 30, 40)
private val maxLengths = listOf(30, 60, 120)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VoicemailSettings(repo: SettingsRepository, chats: List<ChatItem>, callsOn: Boolean) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val mode by repo.observeString(CALL_VM_MODE_KEY, CALL_RULE_OFF).collectAsState(initial = CALL_RULE_OFF)
    val delay by repo.observeString(CALL_VM_DELAY_KEY, "20").collectAsState(initial = "20")
    val max by repo.observeString(CALL_VM_MAX_KEY, "60").collectAsState(initial = "60")
    val recordFrom by repo.observeString(CALL_VM_RECORD_KEY, CALL_VM_RECORD_BEEP).collectAsState(initial = CALL_VM_RECORD_BEEP)
    val beep by repo.observeBoolean(CALL_VM_BEEP_KEY, true).collectAsState(initial = true)
    val recGreeting by repo.observeBoolean(CALL_VM_GREETING_REC_KEY, true).collectAsState(initial = true)
    val source by repo.observeString(CALL_VM_SOURCE_KEY, "").collectAsState(initial = "")
    val savedText by repo.observeString(CALL_VM_TEXT_KEY, "").collectAsState(initial = "")
    val defaultText = remember { VoicemailGreeting.defaultText(context) }
    var text by remember(savedText) { mutableStateOf(savedText.ifBlank { defaultText }) }
    var hasGreeting by remember { mutableStateOf(VoicemailGreeting.exists(context)) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var editText by remember { mutableStateOf(false) }
    val showText = !hasGreeting || source.isBlank() || source == "text" || editText
    var seconds by remember { mutableStateOf(VoicemailGreeting.seconds(context)) }

    fun stopPreview() { preview?.release(); preview = null; playing = false }
    fun refresh() { hasGreeting = VoicemailGreeting.exists(context); seconds = VoicemailGreeting.seconds(context) }
    fun togglePlay() {
        if (playing) { stopPreview(); return }
        preview = runCatching {
            MediaPlayer().apply {
                setDataSource(VoicemailGreeting.file(context).absolutePath)
                prepare()
                setOnCompletionListener { it.release(); preview = null; playing = false }
                start()
            }
        }.getOrNull()
        playing = preview != null
    }
    val recorder = remember { VoicemailGreeting.Recorder(context) }

    DisposableEffect(Unit) {
        onDispose { recorder.cancel(); preview?.release() }
    }

    fun speak() {
        if (busy) return
        busy = true
        note = null
        scope.launch {
            stopPreview()
            repo.setString(CALL_VM_TEXT_KEY, text)
            val ok = VoicemailGreeting.synthesize(context, text.trim().ifBlank { defaultText })
            if (ok) { repo.setString(CALL_VM_SOURCE_KEY, "text"); editText = false }
            refresh()
            note = resources.getString(if (ok) R.string.voicemail_greeting_saved else R.string.voicemail_greeting_failed)
            busy = false
        }
    }

    fun finishRecording() {
        recording = false
        val ok = recorder.stop()
        if (ok) scope.launch { repo.setString(CALL_VM_SOURCE_KEY, "recorded") }
        refresh()
        note = if (ok) resources.getString(R.string.voicemail_greeting_saved) else null
    }

    fun beginRecording() {
        stopPreview()
        recording = recorder.start(scope) { finishRecording() }
    }

    var showLibrary by remember { mutableStateOf(false) }

    fun importUri(uri: android.net.Uri) {
        busy = true
        note = null
        stopPreview()
        scope.launch {
            val ok = VoicemailGreeting.importAudio(context, uri)
            if (ok) repo.setString(CALL_VM_SOURCE_KEY, "file:" + displayName(context, uri))
            refresh()
            note = resources.getString(if (ok) R.string.voicemail_greeting_saved else R.string.voicemail_greeting_import_failed)
            busy = false
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri(uri)
    }

    if (showLibrary) androidx.compose.ui.window.Dialog(
        onDismissRequest = { showLibrary = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        com.whatsgo2.app.ui.chat.AttachmentLibrarySheet(
            library = com.whatsgo2.app.ui.chat.AttachmentLibrary.AUDIO,
            selectionLimit = 1,
            onDismiss = { showLibrary = false },
            onOpenSystemPicker = {
                showLibrary = false
                audioPicker.launch(arrayOf("audio/*"))
            },
            onConfirm = { uris ->
                showLibrary = false
                uris.firstOrNull()?.let(::importUri)
            }
        )
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginRecording() else note = resources.getString(R.string.voicemail_greeting_mic)
    }

    LaunchedEffect(mode) {
        if (mode != CALL_RULE_OFF) com.whatsgo2.app.push.PushSetup.enableForCalls(context, userAction = false)
        if (mode != CALL_RULE_OFF && !VoicemailGreeting.exists(context)) {
            if (VoicemailGreeting.synthesize(context, defaultText)) { repo.setString(CALL_VM_SOURCE_KEY, "text"); refresh() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RuleCard(
            repo, chats, CALL_VM_MODE_KEY, CALL_VM_USERS_KEY,
            Icons.Filled.Voicemail, R.string.voicemail_setting_title, R.string.voicemail_setting_body,
            index = 0, count = 3
        )
        GroupedItem(index = 1, count = 3) {
            Text(stringResource(R.string.voicemail_delay_title), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            ConnectedChoiceRow(
                options = delays.map { ChoiceOption(stringResource(R.string.voicemail_delay_seconds, it)) },
                selectedIndex = delays.indexOf(delay.toIntOrNull()).coerceAtLeast(0),
                onSelect = { scope.launch { repo.setString(CALL_VM_DELAY_KEY, delays[it].toString()) } }
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.voicemail_beep_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.voicemail_beep_body),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = beep, onCheckedChange = { scope.launch { repo.setBoolean(CALL_VM_BEEP_KEY, it) } })
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.voicemail_rec_greeting_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.voicemail_rec_greeting_body),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = recGreeting, onCheckedChange = { scope.launch { repo.setBoolean(CALL_VM_GREETING_REC_KEY, it) } })
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.voicemail_record_from_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.voicemail_record_from_body),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            ConnectedChoiceRow(
                options = listOf(
                    ChoiceOption(stringResource(if (beep) R.string.voicemail_record_after_beep else R.string.voicemail_record_after_greeting)),
                    ChoiceOption(stringResource(R.string.voicemail_record_on_answer))
                ),
                selectedIndex = if (recordFrom == CALL_VM_RECORD_ANSWER) 1 else 0,
                onSelect = { scope.launch { repo.setString(CALL_VM_RECORD_KEY, if (it == 1) CALL_VM_RECORD_ANSWER else CALL_VM_RECORD_BEEP) } }
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.voicemail_max_title), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            ConnectedChoiceRow(
                options = maxLengths.map {
                    ChoiceOption(
                        if (it < 60) stringResource(R.string.voicemail_delay_seconds, it)
                        else stringResource(R.string.voicemail_max_minutes, it / 60)
                    )
                },
                selectedIndex = maxLengths.indexOf(max.toIntOrNull()).coerceAtLeast(1),
                onSelect = { scope.launch { repo.setString(CALL_VM_MAX_KEY, maxLengths[it].toString()) } }
            )
        }
        GroupedItem(index = 2, count = 3) {
            Text(stringResource(R.string.voicemail_greeting_title), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.voicemail_greeting_in_use),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (hasGreeting) {
                            val label = when {
                                source == "recorded" -> stringResource(R.string.voicemail_greeting_source_recorded)
                                source.startsWith("file:") -> source.removePrefix("file:")
                                source == "text" -> stringResource(R.string.voicemail_greeting_source_text)
                                else -> stringResource(R.string.voicemail_greeting_source_custom)
                            }
                            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(R.string.voicemail_greeting_length, seconds),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else {
                            Text(
                                stringResource(R.string.voicemail_greeting_none),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    if (hasGreeting && !recording && !busy) {
                        IconButton(onClick = ::togglePlay) {
                            Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, stringResource(if (playing) R.string.voicemail_greeting_stop_playing else R.string.voicemail_greeting_play))
                        }
                        IconButton(onClick = {
                            stopPreview()
                            VoicemailGreeting.delete(context)
                            scope.launch { repo.setString(CALL_VM_SOURCE_KEY, "") }
                            refresh()
                            note = null
                        }) {
                            Icon(Icons.Filled.Delete, stringResource(R.string.voicemail_greeting_remove))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.voicemail_greeting_change),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            if (showText) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(300) },
                    label = { Text(stringResource(R.string.voicemail_greeting_text_label)) },
                    enabled = !recording && !busy,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (showText) speak() else editText = true }, enabled = !recording && !busy) {
                    if (busy) LoadingIndicator(Modifier.width(20.dp).height(20.dp))
                    else Icon(Icons.Filled.RecordVoiceOver, null, Modifier.width(18.dp).height(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (showText) R.string.voicemail_greeting_speak else R.string.voicemail_greeting_write_text))
                }
                FilledTonalButton(
                    onClick = {
                        if (recording) finishRecording()
                        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    enabled = !busy
                ) {
                    Icon(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, null, Modifier.width(18.dp).height(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (recording) R.string.voicemail_greeting_stop else R.string.voicemail_greeting_record))
                }
                FilledTonalButton(onClick = { showLibrary = true }, enabled = !recording && !busy) {
                    Icon(Icons.Filled.AudioFile, null, Modifier.width(18.dp).height(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.voicemail_greeting_pick))
                }
            }
            note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private fun displayName(context: android.content.Context, uri: android.net.Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

@Composable
internal fun VoicemailSettingsSheet(repo: SettingsRepository, chats: List<ChatItem>, callsOn: Boolean, onDismiss: () -> Unit) {
    com.whatsgo2.app.ui.components.AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(R.string.voicemail_setting_title),
                style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 16.dp)
            )
            VoicemailSettings(repo, chats, callsOn)
        }
    }
}

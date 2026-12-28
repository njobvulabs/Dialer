package com.whatsgo2.app.ui.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.PhoneMissed
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.CALLS_ENABLED_KEY
import com.whatsgo2.app.core.CALL_BUSY_MODE_KEY
import com.whatsgo2.app.core.CALL_BUSY_USERS_KEY
import com.whatsgo2.app.core.CALL_FULL_SCREEN_KEY
import com.whatsgo2.app.core.CALL_MISSED_ALERT_KEY
import com.whatsgo2.app.core.CALL_REJECT_MODE_KEY
import com.whatsgo2.app.core.CALL_REJECT_USERS_KEY
import com.whatsgo2.app.core.CALL_RING_KEY
import com.whatsgo2.app.core.CALL_RULE_ALL
import com.whatsgo2.app.core.CALL_RULE_OFF
import com.whatsgo2.app.core.CALL_RULE_SELECTED
import com.whatsgo2.app.core.CALL_VIBRATE_KEY
import com.whatsgo2.app.core.CALL_WAKE_KEY
import com.whatsgo2.app.core.setCallsEnabled
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.di.appViewModel
import com.whatsgo2.app.push.PushSetup
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.ChatPicker
import com.whatsgo2.app.ui.home.ChatListViewModel
import com.whatsgo2.app.ui.settings.components.SettingsToggleItem
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.GroupedToggleItem
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import kotlinx.coroutines.launch

private val ruleModes = listOf(CALL_RULE_OFF, CALL_RULE_ALL, CALL_RULE_SELECTED)

@Composable
fun CallSettingsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val chatList: ChatListViewModel = appViewModel()
    val chats by chatList.chats.collectAsStateWithLifecycle()
    val callsOn by repo.observeBoolean(CALLS_ENABLED_KEY, false).collectAsState(initial = false)
    val wake by repo.observeBoolean(CALL_WAKE_KEY, true).collectAsState(initial = true)
    val ring by repo.observeBoolean(CALL_RING_KEY, true).collectAsState(initial = true)
    val vibrate by repo.observeBoolean(CALL_VIBRATE_KEY, true).collectAsState(initial = true)
    val fullScreen by repo.observeBoolean(CALL_FULL_SCREEN_KEY, true).collectAsState(initial = true)
    val missed by repo.observeBoolean(CALL_MISSED_ALERT_KEY, true).collectAsState(initial = true)

    var showVoicemailSettings by rememberSaveable { mutableStateOf(false) }

    fun set(key: String, on: Boolean) = scope.launch { repo.setBoolean(key, on) }

    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(R.string.call_settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 16.dp)
            )

            MasterSwitch(callsOn) { scope.launch { repo.setCallsEnabled(it) } }

            Spacer(Modifier.height(24.dp))
            SettingsSectionLabel(stringResource(R.string.call_settings_incoming))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val items = buildList<@Composable (Int, Int) -> Unit> {
                    if (PushSetup.supported) add { i, n ->
                        SettingsToggleItem(
                            Icons.Filled.NotificationsActive, stringResource(R.string.call_settings_wake),
                            stringResource(R.string.call_settings_wake_body), wake, { set(CALL_WAKE_KEY, it) },
                            enabled = callsOn, index = i, count = n
                        )
                    }
                    add { i, n ->
                        SettingsToggleItem(
                            Icons.Filled.Fullscreen, stringResource(R.string.call_settings_full_screen),
                            stringResource(R.string.call_settings_full_screen_body), fullScreen,
                            { set(CALL_FULL_SCREEN_KEY, it) }, enabled = callsOn, index = i, count = n
                        )
                    }
                    add { i, n ->
                        SettingsToggleItem(
                            Icons.Filled.VolumeUp, stringResource(R.string.call_settings_ring),
                            stringResource(R.string.call_settings_ring_body), ring, { set(CALL_RING_KEY, it) },
                            enabled = callsOn, index = i, count = n
                        )
                    }
                    add { i, n ->
                        SettingsToggleItem(
                            Icons.Filled.Vibration, stringResource(R.string.call_settings_vibrate),
                            stringResource(R.string.call_settings_vibrate_body), vibrate, { set(CALL_VIBRATE_KEY, it) },
                            enabled = callsOn, index = i, count = n
                        )
                    }
                    add { i, n ->
                        SettingsToggleItem(
                            Icons.Filled.CallMissed, stringResource(R.string.call_settings_missed),
                            stringResource(R.string.call_settings_missed_body), missed,
                            { set(CALL_MISSED_ALERT_KEY, it) }, enabled = callsOn, index = i, count = n
                        )
                    }
                }
                items.forEachIndexed { i, row -> row(i, items.size) }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSectionLabel(stringResource(R.string.voicemail_setting_title))
            val vmMode by repo.observeString(com.whatsgo2.app.core.CALL_VM_MODE_KEY, CALL_RULE_OFF).collectAsState(initial = CALL_RULE_OFF)
            val vmUsers by repo.observeStringSet(com.whatsgo2.app.core.CALL_VM_USERS_KEY).collectAsState(initial = emptySet())
            androidx.compose.material3.Surface(
                onClick = { showVoicemailSettings = true },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.whatsgo2.app.ui.settings.components.TonalIcon(Icons.Filled.Voicemail)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.voicemail_setting_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            when (vmMode) {
                                CALL_RULE_ALL -> stringResource(R.string.call_rule_all)
                                CALL_RULE_SELECTED -> pluralStringResource(R.plurals.call_rule_chosen, vmUsers.size, vmUsers.size)
                                else -> stringResource(R.string.call_rule_off)
                            },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (showVoicemailSettings) AppBottomSheet(onDismiss = { showVoicemailSettings = false }) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)
                ) {
                    Text(
                        stringResource(R.string.voicemail_setting_title),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 16.dp)
                    )
                    VoicemailSettings(repo, chats, callsOn)
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSectionLabel(stringResource(R.string.call_settings_filtering))
            Text(
                stringResource(R.string.call_settings_filtering_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RuleCard(
                    repo, chats, CALL_REJECT_MODE_KEY, CALL_REJECT_USERS_KEY,
                    Icons.Filled.PhoneDisabled, R.string.call_settings_reject, R.string.call_settings_reject_body,
                    index = 0, count = 2
                )
                RuleCard(
                    repo, chats, CALL_BUSY_MODE_KEY, CALL_BUSY_USERS_KEY,
                    Icons.Filled.PhoneMissed, R.string.call_settings_busy, R.string.call_settings_busy_body,
                    index = 1, count = 2
                )
            }

            if (callsOn) {
                Spacer(Modifier.height(16.dp))
                TextButton(
                    onClick = { scope.launch { repo.setCallsEnabled(false) }; onDismiss() },
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Filled.PhoneDisabled, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.calls_turn_off))
                }
            }
        }
    }
}

@Composable
private fun MasterSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    GroupedToggleItem(
        checked = checked, onCheckedChange = onChange,
        color = if (checked) cs.primaryContainer else cs.surfaceContainer
    ) {
        val content = if (checked) cs.onPrimaryContainer else cs.onSurface
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Call, contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.ui_allow_calls),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = content
                )
                Text(
                    stringResource(R.string.call_settings_allow_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (checked) cs.onPrimaryContainer else cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked, onCheckedChange = null,
                thumbContent = if (checked) {
                    { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
    }
}

@Composable
internal fun RuleCard(
    repo: SettingsRepository,
    chats: List<com.whatsgo2.app.ui.home.ChatItem>,
    modeKey: String,
    usersKey: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: Int,
    body: Int,
    index: Int,
    count: Int
) {
    val scope = rememberCoroutineScope()
    val mode by repo.observeString(modeKey, CALL_RULE_OFF).collectAsState(initial = CALL_RULE_OFF)
    val users by repo.observeStringSet(usersKey).collectAsState(initial = emptySet())
    var picking by rememberSaveable { mutableStateOf(false) }

    GroupedItem(index = index, count = count) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            com.whatsgo2.app.ui.settings.components.TonalIcon(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    stringResource(body), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        ConnectedChoiceRow(
            options = listOf(
                ChoiceOption(stringResource(R.string.call_rule_off)),
                ChoiceOption(stringResource(R.string.call_rule_all)),
                ChoiceOption(stringResource(R.string.call_rule_selected))
            ),
            selectedIndex = ruleModes.indexOf(mode).coerceAtLeast(0),
            onSelect = { scope.launch { repo.setString(modeKey, ruleModes[it]) } }
        )
        if (mode == CALL_RULE_SELECTED) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { picking = true }) {
                Text(
                    if (users.isEmpty()) stringResource(R.string.call_rule_choose)
                    else pluralStringResource(R.plurals.call_rule_chosen, users.size, users.size)
                )
            }
        }
    }

    if (picking) {
        AppBottomSheet(onDismiss = { picking = false }) {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(
                    stringResource(title), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp)
                )
                ChatPicker(
                    chats = chats,
                    eligible = { !it.isGroup && !it.isChannel && !it.id.endsWith("@lid") && !it.id.endsWith("@broadcast") },
                    searchHint = stringResource(R.string.ui_search_people),
                    emptyText = stringResource(R.string.ui_no_contacts_to_call),
                    listMaxHeight = 420.dp
                ) { picked ->
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picking = false }) { Text(stringResource(R.string.call_rule_cancel)) }
                        Button(
                            enabled = picked.isNotEmpty(),
                            onClick = {
                                val chosen = picked.map { it.id.substringBefore('@').substringBefore(':') }.toSet()
                                scope.launch {
                                    users.forEach { repo.setInStringSet(usersKey, it, false) }
                                    chosen.forEach { repo.setInStringSet(usersKey, it, true) }
                                }
                                picking = false
                            }
                        ) { Text(stringResource(R.string.call_rule_save)) }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

package com.whatsgo2.app.ui.group

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.GroupMember
import com.whatsgo2.app.core.JoinRequest
import com.whatsgo2.app.core.memberFailureReason
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.chat.timerLabel
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.ChatPicker
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.theme.GroupedItem

private val TIMER_CHOICES = listOf(0L, 86_400L, 604_800L, 7_776_000L)

@Composable
internal fun SheetTitle(title: String, body: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    if (body != null) {
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(16.dp))
}

private fun Modifier.sheetPadding() = padding(horizontal = 20.dp).padding(bottom = 24.dp)

/** Edits the group name or description. Save stays off until the text is valid and different. */
@Composable
internal fun EditTextDialog(
    title: String,
    initial: String,
    maxLength: Int,
    singleLine: Boolean,
    allowEmpty: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val length = text.codePointCount(0, text.length)
    val trimmed = text.trim()
    val valid = length <= maxLength && (allowEmpty || trimmed.isNotEmpty()) && trimmed != initial.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = if (singleLine) it.replace("\n", "") else it },
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 8,
                isError = length > maxLength,
                supportingText = { Text(stringResource(R.string.ui_x_of_y_characters, length, maxLength)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(trimmed) }, enabled = valid) { Text(stringResource(R.string.ui_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}

@Composable
internal fun TimerSheet(current: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SheetTitle(
                stringResource(R.string.ui_disappearing_messages_2),
                stringResource(R.string.ui_disappearing_group_body)
            )
            TIMER_CHOICES.forEachIndexed { i, seconds ->
                GroupedItem(
                    index = i, count = TIMER_CHOICES.size, role = Role.RadioButton,
                    onClick = { if (seconds != current) onPick(seconds) else onDismiss() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            timerLabel(resources, seconds),
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)
                        )
                        RadioButton(selected = seconds == current, onClick = null)
                    }
                }
            }
        }
    }
}

internal fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
internal fun InviteSheet(link: String, canReset: Boolean, onReset: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SheetTitle(stringResource(R.string.ui_invite_link), stringResource(R.string.ui_invite_link_body))
            GroupedItem { Text(link, style = MaterialTheme.typography.bodyLarge) }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { shareText(context, link) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_share))
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(resources.getString(R.string.ui_invite_link), link))
                    Toast.makeText(context, resources.getString(R.string.ui_link_copied), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_copy_link))
            }
            if (canReset) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ui_reset_link), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** What you can do with one member. A null action isn't available to you. */
@Composable
internal fun MemberSheet(
    member: GroupMember,
    avatar: String?,
    onMessage: (() -> Unit)?,
    onToggleAdmin: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    class Choice(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val destructive: Boolean, val run: () -> Unit)
    val choices = buildList {
        onMessage?.let { add(Choice(stringResource(R.string.ui_message), Icons.AutoMirrored.Filled.Chat, false, it)) }
        onToggleAdmin?.let {
            val label = if (member.isAdmin) R.string.ui_dismiss_as_admin else R.string.ui_make_group_admin
            add(Choice(stringResource(label), Icons.Filled.AdminPanelSettings, false, it))
        }
        onRemove?.let { add(Choice(stringResource(R.string.ui_remove_from_group), Icons.Filled.PersonRemove, true, it)) }
    }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(image = avatar, size = 56.dp)
                Spacer(Modifier.width(16.dp))
                Text(
                    member.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(14.dp))
            choices.forEachIndexed { i, choice ->
                val tint = if (choice.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                GroupedItem(index = i, count = choices.size, onClick = choice.run) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(choice.icon, contentDescription = null, tint = tint)
                        Spacer(Modifier.width(16.dp))
                        Text(choice.label, style = MaterialTheme.typography.bodyLarge, color = tint)
                    }
                }
            }
        }
    }
}

/** Pick people to add. Candidates are loaded when the sheet opens. */
@Composable
internal fun AddMembersSheet(
    candidates: suspend () -> List<ChatItem>,
    onAdd: (List<ChatItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val people by produceState<List<ChatItem>?>(null) { value = candidates() }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding()) {
            SheetTitle(stringResource(R.string.ui_add_members))
            val list = people
            if (list == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
            } else {
                ChatPicker(
                    chats = list,
                    eligible = { true },
                    searchHint = stringResource(R.string.ui_search_people),
                    emptyText = stringResource(R.string.ui_no_one_else_to_add_yet),
                    listMaxHeight = 420.dp
                ) { picked ->
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onAdd(picked) }, enabled = picked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (picked.size > 1) stringResource(R.string.ui_add_x_people, picked.size)
                            else stringResource(R.string.ui_add_1_person)
                        )
                    }
                }
            }
        }
    }
}

/** Pick one of your groups to link to the community. */
@Composable
internal fun LinkGroupSheet(
    candidates: suspend () -> List<ChatItem>,
    onPick: (ChatItem) -> Unit,
    onDismiss: () -> Unit
) {
    val groups by produceState<List<ChatItem>?>(null) { value = candidates() }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding()) {
            SheetTitle(stringResource(R.string.ui_add_existing_group), stringResource(R.string.ui_add_existing_group_body))
            val list = groups
            if (list == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
            } else {
                ChatPicker(
                    chats = list,
                    eligible = { true },
                    searchHint = stringResource(R.string.ui_search_chats),
                    emptyText = stringResource(R.string.ui_no_groups_to_add),
                    listMaxHeight = 420.dp,
                    maxSelection = 1
                ) { picked ->
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { picked.firstOrNull()?.let(onPick) }, enabled = picked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) { Text(stringResource(R.string.ui_add_to_community)) }
                }
            }
        }
    }
}

@Composable
internal fun JoinRequestsSheet(
    requests: List<JoinRequest>,
    avatars: Map<String, String>,
    busy: Boolean,
    onResolve: (JoinRequest, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.sheetPadding()) {
            SheetTitle(stringResource(R.string.ui_join_requests))
            if (requests.isEmpty()) {
                Text(
                    stringResource(R.string.ui_no_join_requests), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(requests, key = { _, r -> r.requestId }) { i, request ->
                    val name = request.name.ifBlank { request.jid.substringBefore('@') }
                    GroupedItem(index = i, count = requests.size) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(image = avatars[request.jid], size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (request.requestedAt > 0) Text(
                                    TimeFormatter.date(request.requestedAt * 1000),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onResolve(request, false) }, enabled = !busy) {
                                Icon(Icons.Filled.Close, stringResource(R.string.ui_reject_x, name))
                            }
                            FilledTonalIconButton(onClick = { onResolve(request, true) }, enabled = !busy) {
                                Icon(Icons.Filled.Check, stringResource(R.string.ui_approve_x, name))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Who a member change failed for and why, with the invite link as the way round it. */
@Composable
internal fun FailuresDialog(failures: List<NamedFailure>, inviteLink: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_some_changes_failed)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                failures.forEach { Text(stringResource(memberFailureReason(it.code), it.name)) }
            }
        },
        confirmButton = {
            if (inviteLink.isNotBlank()) {
                TextButton(onClick = { shareText(context, inviteLink); onDismiss() }) {
                    Text(stringResource(R.string.ui_share_invite_link))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_close)) }
            }
        },
        dismissButton = if (inviteLink.isNotBlank()) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_close)) } }
        } else null
    )
}

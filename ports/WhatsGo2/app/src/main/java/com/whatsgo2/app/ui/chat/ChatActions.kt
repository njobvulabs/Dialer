package com.whatsgo2.app.ui.chat

import androidx.annotation.StringRes
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.ui.semantics.Role

import com.whatsgo2.app.core.ViewOnceKind
import com.whatsgo2.app.ui.components.SelectionAction
import com.whatsgo2.app.ui.components.SelectionBar
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.ChatPicker
import com.whatsgo2.app.R

import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.ui.TimeFormatter
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.GroupButton
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.extraColors
import com.whatsgo2.app.ui.theme.spatialFast
import coil3.compose.AsyncImage
import com.whatsgo2.app.ui.chat.models.ChatMessage
import com.whatsgo2.app.ui.chat.models.MediaAttachment
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.home.ChatItem
import java.io.File
import java.util.Date
import java.util.Locale

const val MAX_PINS = 3                      // WhatsApp allows 3 pinned messages per chat
const val MAX_FORWARD_CHATS = 5             // WhatsApp forwards to at most 5 chats at once
const val DELETE_WINDOW_SEC = 216_000L      // 2 days 12 hours

data class PinnedMessage(
    val messageId: String,
    val preview: String,
    val fromMe: Boolean,
    val expiresAt: Long                     // epoch ms, 0 = never
)

data class InfoRow(
    val jid: String,
    val name: String,
    val deliveredAt: Long,                  // epoch seconds, 0 = not yet
    val readAt: Long,
    val playedAt: Long = 0
)

@Composable
fun mediaLabel(media: MediaAttachment?): String = when (media?.type) {
    MediaType.IMAGE -> stringResource(R.string.ui_photo)
    MediaType.VIDEO -> stringResource(R.string.ui_video)
    MediaType.VOICE -> stringResource(R.string.ui_voice_message)
    MediaType.AUDIO -> media.fileName ?: stringResource(R.string.ui_audio)
    MediaType.DOCUMENT -> media.fileName ?: stringResource(R.string.ui_document)
    MediaType.STICKER -> stringResource(R.string.ui_sticker)
    null -> ""
}

// ---------------------------------------------------------------------------
// Selection top bar
// ---------------------------------------------------------------------------

@Composable
fun SelectionTopBar(
    count: Int,
    canPin: Boolean,
    isPinned: Boolean,
    canInfo: Boolean,
    canForward: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onClose: () -> Unit,
    onPin: () -> Unit,
    onInfo: () -> Unit,
    onForward: () -> Unit,
    onDelete: () -> Unit,
    canCopy: Boolean,
    canShare: Boolean,
    canSave: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    /** Everything selected is audio, which is saved with the music. */
    savesToMusic: Boolean = false
) {
    val actions = buildList {
        if (canInfo) add(SelectionAction(Icons.Filled.Info, stringResource(R.string.ui_message_info), onInfo))
        if (canEdit) add(SelectionAction(Icons.Filled.Edit, stringResource(R.string.ui_edit_message), onEdit))
        if (canForward) add(SelectionAction(Icons.AutoMirrored.Filled.Forward, stringResource(R.string.ui_forward), onForward))
        add(SelectionAction(Icons.Filled.Delete, stringResource(R.string.ui_delete), onDelete, destructive = true))
    }
    val overflow = buildList {
        if (canCopy) add(SelectionAction(Icons.Filled.ContentCopy, stringResource(R.string.ui_copy), onCopy))
        if (canShare) add(SelectionAction(Icons.Filled.Share, stringResource(R.string.ui_share), onShare))
        val saveLabel = if (savesToMusic) R.string.attachment_view_once_save_audio else R.string.ui_save_to_gallery
        if (canSave) add(SelectionAction(Icons.Filled.Download, stringResource(saveLabel), onSave))
        if (canPin) add(
            SelectionAction(
                if (isPinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                if (isPinned) stringResource(R.string.ui_unpin) else stringResource(R.string.ui_pin),
                onPin, active = isPinned
            )
        )
    }
    // Same surface, same 76 dp height as ConversationTopBar, so the swap does not shift the list.
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp, shadowElevation = 0.dp) {
        SelectionBar(
            count = count,
            onClose = onClose,
            actions = actions,
            overflow = overflow,
            // four buttons leave room for the number only
            countText = {
                if (actions.size + (if (overflow.isEmpty()) 0 else 1) >= 4) "%d".format(it)
                else stringResource(R.string.ui_x_selected, it)
            },
            countSize = 18.sp,
            modifier = Modifier.statusBarsPadding().height(76.dp).padding(horizontal = 4.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Pinned banner (tap = jump to message, then show the next pin)
// ---------------------------------------------------------------------------

@Composable
fun PinnedBanner(pins: List<PinnedMessage>, onClick: (PinnedMessage) -> Unit) {
    if (pins.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    var index by remember(pins.map { it.messageId }) { mutableIntStateOf(0) }
    val cur = pins[index.coerceIn(0, pins.lastIndex)]

    Surface(
        color = cs.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                onClick(cur)
                index = (index + 1) % pins.size
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pins.size > 1) {
                Column(
                    modifier = Modifier.height(32.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    pins.forEachIndexed { i, _ ->
                        Box(
                            Modifier
                                .width(3.dp)
                                .weight(1f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i == index) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.3f))
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (pins.size > 1) stringResource(R.string.ui_pinned_message_x_of_x, index + 1, pins.size) else stringResource(R.string.ui_pinned_message),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Text(
                    cur.preview.ifBlank { stringResource(R.string.ui_message) },
                    fontSize = 13.sp,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Filled.PushPin, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Delete dialog
// ---------------------------------------------------------------------------

@Composable
fun DeleteMessagesDialog(
    count: Int,
    canForEveryone: Boolean,
    onForMe: () -> Unit,
    onForEveryone: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cs.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (count == 1) stringResource(R.string.ui_delete_message) else stringResource(R.string.ui_delete_x_messages, count),
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(8.dp))
                if (canForEveryone) {
                    Button(
                        onClick = onForEveryone,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.errorContainer, contentColor = cs.onErrorContainer
                        )
                    ) { Text(stringResource(com.whatsgo2.app.R.string.ui_delete_for_everyone)) }
                }
                FilledTonalButton(onClick = onForMe, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(stringResource(com.whatsgo2.app.R.string.ui_delete_for_me))
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(stringResource(com.whatsgo2.app.R.string.ui_cancel))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Pin duration dialog
// ---------------------------------------------------------------------------

@Composable
fun PinDurationDialog(onPin: (Long) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(stringResource(R.string.ui_24_hours) to 86_400L, stringResource(R.string.ui_7_days) to 604_800L, stringResource(R.string.ui_30_days) to 2_592_000L)
    var selected by remember { mutableLongStateOf(604_800L) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(com.whatsgo2.app.R.string.ui_choose_how_long_your_pin_lasts)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.ui_you_can_unpin_at_any_time),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                ConnectedChoiceRow(
                    options = options.map { ChoiceOption(it.first) },
                    selectedIndex = options.indexOfFirst { it.second == selected }.coerceAtLeast(0),
                    onSelect = { selected = options[it].second }
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPin(selected) }) { Text(stringResource(com.whatsgo2.app.R.string.ui_pin)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel)) } }
    )
}

// ---------------------------------------------------------------------------
// Forward sheet
// ---------------------------------------------------------------------------

@Composable
fun ForwardSheet(
    chats: List<ChatItem>,
    count: Int,
    onDismiss: () -> Unit,
    onSend: (List<String>) -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                if (count == 1) stringResource(R.string.ui_forward_message_to) else stringResource(R.string.ui_forward_x_messages_to, count),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            ChatPicker(
                chats = chats,
                eligible = { !it.isChannel },
                searchHint = stringResource(R.string.ui_search_chats),
                emptyText = stringResource(R.string.ui_no_chats_yet),
                listMaxHeight = 460.dp,
                maxSelection = MAX_FORWARD_CHATS
            ) { picked ->
                Button(
                    onClick = { onSend(picked.map { it.id }) },
                    enabled = picked.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .navigationBarsPadding()
                ) {
                    Text(
                        if (picked.size >= MAX_FORWARD_CHATS) stringResource(R.string.ui_send_max_x_chats, MAX_FORWARD_CHATS)
                        else if (picked.isEmpty()) stringResource(R.string.ui_select_chats)
                        else stringResource(R.string.ui_send_to_x, picked.size)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Message info sheet
// ---------------------------------------------------------------------------


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInfoSheet(
    message: ChatMessage,
    isGroup: Boolean,
    rows: List<InfoRow>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val readTick = MaterialTheme.extraColors.readTick
    val playedColor = MaterialTheme.extraColors.playedReceipt

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp)
        ) {
            item {
                Text(stringResource(R.string.ui_message_info), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = cs.primaryContainer) {
                    Text(
                        message.text.ifBlank { mediaLabel(message.media) },
                        color = cs.onPrimaryContainer,
                        fontSize = 15.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                if (message.timestamp > 0) InfoLine(stringResource(R.string.ui_sent), TimeFormatter.dateTime(LocalContext.current, message.timestamp * 1000L), null, showTick = false)
                if (message.isDeleted && message.deletedAt > 0) {
                    InfoLine(stringResource(R.string.ui_deleted), TimeFormatter.dateTime(LocalContext.current, 1000L * message.deletedAt), null)
                }
                Spacer(Modifier.height(8.dp))
            }

            if (!isGroup) {
                item {
                    val r = rows.firstOrNull()
                    val played = r?.playedAt ?: 0L
                    playsOf(message)?.let { plays ->
                        InfoLine(
                            label = stringResource(plays.label),
                            value = if (played > 0) TimeFormatter.dateTime(LocalContext.current, 1000L * played) else "—",
                            tint = playedColor.takeIf { played > 0 },
                            icon = plays.icon
                        )
                    }
                    val read = r?.readAt ?: 0L
                    val delivered = r?.deliveredAt ?: 0L
                    val isRead = read > 0 || message.status == MessageStatus.READ
                    val isDelivered = delivered > 0 || isRead || message.status == MessageStatus.DELIVERED
                    InfoLine(
                        stringResource(R.string.ui_read),
                        if (read > 0) TimeFormatter.dateTime(LocalContext.current, 1000L * read) else if (isRead) stringResource(R.string.ui_yes) else "—",
                        if (isRead) readTick else null, doubleTick = true
                    )
                    InfoLine(
                        stringResource(R.string.ui_delivered),
                        if (delivered > 0) TimeFormatter.dateTime(LocalContext.current, 1000L * delivered) else if (isDelivered) stringResource(R.string.ui_yes) else "—",
                        null, doubleTick = true
                    )
                }
            } else {
                playsOf(message)?.let { plays ->
                    val playedBy = rows.filter { it.playedAt > 0 }.sortedByDescending { it.playedAt }
                    item {
                        SectionTitle(
                            title = stringResource(plays.byLabel),
                            tint = playedColor.takeIf { playedBy.isNotEmpty() },
                            count = playedBy.size,
                            icon = plays.icon
                        )
                    }
                    if (playedBy.isEmpty()) item { EmptyHint() }
                    items(playedBy, key = { "p_" + it.jid }) { MemberLine(it.name, TimeFormatter.dateTime(LocalContext.current, 1000L * it.playedAt)) }
                    item { Spacer(Modifier.height(12.dp)) }
                }
                val readBy = rows.filter { it.readAt > 0 }.sortedByDescending { it.readAt }
                val deliveredOnly = rows.filter { it.readAt == 0L && it.deliveredAt > 0 }
                    .sortedByDescending { it.deliveredAt }
                item { SectionTitle(stringResource(R.string.ui_read_by), readTick, readBy.size) }
                if (readBy.isEmpty()) item { EmptyHint() }
                items(readBy, key = { "r_" + it.jid }) { MemberLine(it.name, TimeFormatter.dateTime(LocalContext.current, 1000L * it.readAt)) }
                item { Spacer(Modifier.height(12.dp)); SectionTitle(stringResource(R.string.ui_delivered_to), null, deliveredOnly.size) }
                if (deliveredOnly.isEmpty()) item { EmptyHint() }
                items(deliveredOnly, key = { "d_" + it.jid }) { MemberLine(it.name, TimeFormatter.dateTime(LocalContext.current, 1000L * it.deliveredAt)) }
            }
        }
    }
}

/** How message info names the people who played audio or opened a view-once photo or video. */
private class Plays(@StringRes val label: Int, @StringRes val byLabel: Int, val icon: ImageVector)

private fun playsOf(message: ChatMessage): Plays? {
    val audio = Plays(R.string.audio_played, R.string.audio_played_by, Icons.Filled.Mic)
    return when (message.viewOnceKind) {
        null -> audio.takeIf { message.media?.type == MediaType.VOICE || message.media?.type == MediaType.AUDIO }
        ViewOnceKind.VOICE -> audio.takeIf { message.isMine }
        ViewOnceKind.PHOTO, ViewOnceKind.VIDEO -> Plays(
            R.string.attachment_view_once_opened, R.string.attachment_view_once_opened_by, Icons.Filled.Visibility
        ).takeIf { message.isMine }
        else -> null
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    tint: Color?,
    doubleTick: Boolean = false,
    showTick: Boolean = true,
    icon: ImageVector = if (doubleTick) Icons.Rounded.DoneAll else Icons.Rounded.Check
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showTick) {
            Icon(
                icon, null,
                tint = tint ?: cs.onSurfaceVariant, modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(label, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(title: String, tint: Color?, count: Int, icon: ImageVector = Icons.Rounded.DoneAll) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint ?: cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("$title · $count", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = cs.primary)
    }
}

@Composable
private fun MemberLine(name: String, time: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Person, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(name, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(time, fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun EmptyHint() {
    Text(
        stringResource(R.string.ui_nobody_yet),
        fontSize = 13.sp, fontStyle = FontStyle.Italic,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 28.dp, bottom = 4.dp)
    )
}

package com.whatsgo2.app.ui.calls

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.db.CallOutcome
import com.whatsgo2.app.di.appViewModel
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.call.rememberCallStarter
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import com.whatsgo2.app.ui.components.ChatPicker
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast
import java.util.Calendar
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.core.CALLS_ENABLED_KEY
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import com.whatsgo2.app.core.setCallsEnabled
import com.whatsgo2.app.data.SettingsRepository
import kotlinx.coroutines.launch

private enum class CallFilter { ALL, MISSED }

private enum class DaySection { TODAY, YESTERDAY, EARLIER }

/**
 * The Calls tab: your call history, newest first, grouped by day. Tap a row to open the chat,
 * tap its call button to call back, long-press to remove it. New call picks a contact to call.
 */
@Composable
fun CallsScreen(
    chats: List<ChatItem>,
    bottomPadding: Dp,
    onOpenChat: (ChatItem) -> Unit,
    viewModel: CallsViewModel = appViewModel()
) {
    val calls by viewModel.calls.collectAsState()
    var filter by rememberSaveable { mutableStateOf(CallFilter.ALL) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val startCall = rememberCallStarter()
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepository(context.applicationContext) }
    val callsOn by settingsRepo.observeBoolean(CALLS_ENABLED_KEY, false).collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    var showNotice by rememberSaveable { mutableStateOf(false) }
    if (showNotice) CallsNoticeDialog(onDismiss = { showNotice = false })
    val listState = rememberLazyListState()
    val chatsById = remember(chats) { chats.associateBy { it.id } }

    val shown = remember(calls, filter) {
        if (filter == CallFilter.MISSED) calls.filter { it.outcome == CallOutcome.MISSED } else calls
    }
    val sections = remember(shown) {
        val now = System.currentTimeMillis()
        shown.groupBy { daySection(it.startedAt, now) }.toSortedMap()
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomPadding + 88.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (!callsOn) item(key = "off", contentType = "off") {
                CallsOffCard(onEnable = {
                    scope.launch { settingsRepo.setCallsEnabled(true) }
                    showNotice = true
                })
            }
            if (callsOn) item(key = "turn-off", contentType = "turn-off") {
                // one compact row: the experimental mark on the left, the way out on the right
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ExperimentalBadge()
                    TextButton(onClick = { scope.launch { settingsRepo.setCallsEnabled(false) } }) {
                        Icon(Icons.Filled.PhoneDisabled, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.calls_turn_off))
                    }
                }
            }
            item(key = "filter", contentType = "filter") {
                ConnectedChoiceRow(
                    options = listOf(
                        ChoiceOption(stringResource(R.string.ui_calls_filter_all)),
                        ChoiceOption(stringResource(R.string.ui_calls_filter_missed), Icons.AutoMirrored.Filled.CallMissed)
                    ),
                    selectedIndex = filter.ordinal,
                    onSelect = { filter = CallFilter.entries[it] },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (shown.isEmpty()) {
                item(key = "empty", contentType = "empty") { CallsEmptyState(missedOnly = filter == CallFilter.MISSED) }
            }
            sections.forEach { (section, rows) ->
                item(key = "h-$section", contentType = "header") {
                    SettingsSectionLabel(
                        sectionLabel(section),
                        Modifier.padding(top = 12.dp).animateItem(placementSpec = spatialDefault())
                    )
                }
                items(rows, key = { it.callId }, contentType = { "call" }) { row ->
                    val group = row.groupJid?.let(chatsById::get)
                    CallLogRow(
                        row = row,
                        groupChat = group,
                        showDate = section == DaySection.EARLIER,
                        onOpen = {
                            val target = group ?: chatsById[row.peerJid]
                                ?: ChatItem(id = row.peerJid, name = row.peerName, lastMessage = "", avatarPath = row.peerAvatar)
                            onOpenChat(target)
                        },
                        onCall = { startCall(row.peerJid, row.peerName, row.peerAvatar, row.isVideo) },
                        onRemove = { viewModel.delete(listOf(row.callId)) },
                        modifier = Modifier.animateItem(placementSpec = spatialDefault())
                    )
                }
            }
        }

        // collapses to an icon once you scroll away from the top
        val expanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
        if (callsOn) ExtendedFloatingActionButton(
            onClick = { showPicker = true },
            expanded = expanded,
            icon = { Icon(Icons.Filled.AddIcCall, contentDescription = null) },
            text = { Text(stringResource(R.string.ui_new_call)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomPadding)
        )
    }

    if (showPicker) {
        NewCallSheet(
            chats = chats,
            onDismiss = { showPicker = false },
            onCall = { chat, video ->
                showPicker = false
                startCall(chat.id, chat.name, chat.avatarPath, video)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallLogRow(
    row: CallRow,
    groupChat: ChatItem?,
    showDate: Boolean,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }

    // Expressive press: the row tightens into a rounded card and scales a touch
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed || menuOpen) 20.dp else 0.dp, spatialFast(), label = "call-row-corner")
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spatialFast(), label = "call-row-scale")
    val bg by animateColorAsState(
        if (menuOpen) cs.secondaryContainer else cs.secondaryContainer.copy(alpha = 0f), effectsDefault(), label = "call-row-bg"
    )

    val missed = row.outcome == CallOutcome.MISSED
    val title = when {
        row.isGroup && groupChat != null -> groupChat.name
        else -> row.peerName.ifBlank { stringResource(R.string.ui_call_group) }
    }
    val detail = callDetail(context, row, showDate)
    val canCallBack = !row.isGroup && !row.peerJid.endsWith("@lid")
    val description = "$title, $detail"

    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                .background(bg)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = stringResource(R.string.ui_open_chat_with_x, title),
                    onClick = onOpen,
                    onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuOpen = true }
                )
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(
                image = if (row.isGroup) groupChat?.avatarPath else row.peerAvatar,
                size = 52.dp,
                fallback = if (row.isGroup) AvatarFallback.Group else AvatarFallback.Person
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (missed) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (missed) cs.error else cs.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        directionIcon(row),
                        contentDescription = null,
                        tint = when (row.outcome) {
                            CallOutcome.MISSED, CallOutcome.DECLINED -> cs.error
                            CallOutcome.ANSWERED -> cs.primary
                            else -> cs.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (canCallBack) {
                FilledTonalIconButton(
                    onClick = onCall,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (row.isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                        contentDescription = stringResource(
                            if (row.isVideo) R.string.ui_video_call_x_back else R.string.ui_call_x_back, title
                        )
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, shape = RoundedCornerShape(16.dp)) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_remove_from_call_log)) },
                leadingIcon = { Icon(Icons.Filled.CallEnd, contentDescription = null) },
                onClick = { menuOpen = false; onRemove() }
            )
        }
    }
}

@Composable
private fun CallsEmptyState(missedOnly: Boolean) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (missedOnly) Icons.AutoMirrored.Filled.CallMissed else Icons.Outlined.Call,
                contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(44.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(if (missedOnly) R.string.ui_no_missed_calls else R.string.ui_no_calls_yet),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(if (missedOnly) R.string.ui_no_missed_calls_body else R.string.ui_no_calls_yet_body),
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/** Pick one contact, then choose voice or video. Groups and channels can't be called from here. */
@Composable
private fun NewCallSheet(chats: List<ChatItem>, onDismiss: () -> Unit, onCall: (ChatItem, Boolean) -> Unit) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.ui_new_call),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                stringResource(R.string.ui_choose_someone_to_call),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            ChatPicker(
                chats = chats,
                eligible = { !it.isGroup && !it.isChannel && !it.id.endsWith("@lid") && !it.id.endsWith("@broadcast") },
                searchHint = stringResource(R.string.ui_search_people),
                emptyText = stringResource(R.string.ui_no_contacts_to_call),
                listMaxHeight = 420.dp,
                maxSelection = 1
            ) { picked ->
                val chat = picked.firstOrNull()
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { chat?.let { onCall(it, true) } },
                        enabled = chat != null,
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Filled.Videocam, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_video_call))
                    }
                    Button(
                        onClick = { chat?.let { onCall(it, false) } },
                        enabled = chat != null,
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_voice_call))
                    }
                }
            }
        }
    }
}

private fun directionIcon(row: CallRow) = when {
    row.outcome == CallOutcome.VOICE_CHAT -> Icons.Filled.Groups
    row.outcome == CallOutcome.MISSED -> Icons.AutoMirrored.Filled.CallMissed
    row.incoming -> Icons.AutoMirrored.Filled.CallReceived
    else -> Icons.AutoMirrored.Filled.CallMade
}

@Composable
private fun sectionLabel(section: DaySection) = when (section) {
    DaySection.TODAY -> stringResource(R.string.ui_today)
    DaySection.YESTERDAY -> stringResource(R.string.ui_yesterday)
    DaySection.EARLIER -> stringResource(R.string.ui_calls_earlier)
}

private fun daySection(atMs: Long, nowMs: Long): DaySection {
    val startOfToday = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return when {
        atMs >= startOfToday -> DaySection.TODAY
        atMs >= startOfToday - DateUtils.DAY_IN_MILLIS -> DaySection.YESTERDAY
        else -> DaySection.EARLIER
    }
}

/** "Missed · 14:32", "Outgoing · 14:32 · 2:15", "Group call · Voice chat · Mon 12 Nov, 09:10". */
private fun callDetail(context: Context, row: CallRow, showDate: Boolean): String {
    val kind = when (row.outcome) {
        CallOutcome.MISSED -> context.getString(R.string.ui_call_missed)
        CallOutcome.DECLINED -> context.getString(R.string.ui_call_log_declined)
        CallOutcome.UNANSWERED -> context.getString(R.string.ui_call_not_answered)
        CallOutcome.VOICE_CHAT -> context.getString(R.string.ui_call_voice_chat)
        CallOutcome.ANSWERED ->
            context.getString(if (row.incoming) R.string.ui_call_incoming else R.string.ui_call_outgoing)
    }
    val time = if (showDate) {
        DateUtils.formatDateTime(
            context, row.startedAt,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL or
                    DateUtils.FORMAT_SHOW_TIME
        )
    } else TimeFormatter.clock(context, row.startedAt)
    return buildList {
        if (row.isGroup && row.outcome != CallOutcome.VOICE_CHAT) add(context.getString(R.string.ui_call_group))
        add(kind)
        add(time)
        if (row.outcome == CallOutcome.ANSWERED && row.durationSec > 0) add(DateUtils.formatElapsedTime(row.durationSec))
    }.joinToString(" · ")
}

/** Shown at the top of the Calls tab while calls are turned off, with the way to turn them on. */
@Composable
private fun CallsOffCard(onEnable: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.secondaryContainer,
        contentColor = cs.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.PhoneDisabled, contentDescription = null)
                Text(stringResource(R.string.calls_off_title), style = MaterialTheme.typography.titleLarge)
            }
            ExperimentalBadge()
            Text(stringResource(R.string.calls_off_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onEnable, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.calls_off_action))
            }
        }
    }
}

package com.whatsgo2.app.ui.updates

import com.whatsgo2.app.ui.components.ConfirmDialog
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.combinedClickable
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.getValue
import com.whatsgo2.app.ui.theme.spatialFast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.graphicsLayer
import com.whatsgo2.app.ui.theme.effectsDefault
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
import com.whatsgo2.app.ui.home.ChatItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.db.StatusEntity
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback

data class ContactStatusGroup(
    val senderJid: String,
    val senderName: String,
    val statuses: List<StatusEntity>
) {
    val latest: StatusEntity get() = statuses.last()
    val allViewed: Boolean get() = statuses.all { it.viewed }
    val count: Int get() = statuses.size
}

/** The Updates tab: a row of status cards, then the channels you follow. */
@Composable
fun UpdatesScreen(
    myStatuses: List<StatusEntity>,
    contactGroups: List<ContactStatusGroup>,
    onOpenMyStatus: (Offset) -> Unit,
    onOpenContactGroup: (ContactStatusGroup, Offset) -> Unit,
    onCompose: () -> Unit,
    bottomPadding: Dp = 110.dp,
    avatars: Map<String, String> = emptyMap(),
    onAvatarNeeded: (String) -> Unit = {},
    viewerCounts: Map<String, Int> = emptyMap(),
    posting: Int = 0,
    ownAvatar: String? = null,
    ownName: String = "",
    channels: List<ChatItem> = emptyList(),
    channelsLoaded: Boolean = true,
    onOpenChannel: (ChatItem) -> Unit = {},
    onAddChannel: () -> Unit = {},
    hiddenSenders: Set<String> = emptySet(),
    onSetHidden: (String, Boolean) -> Unit = { _, _ -> }
) {
    val (hiddenGroups, shownGroups) = remember(contactGroups, hiddenSenders) {
        contactGroups.partition { statusPerson(it.senderJid) in hiddenSenders }
    }
    // unseen people first, then those already watched
    val ordered = remember(shownGroups) { shownGroups.filter { !it.allViewed } + shownGroups.filter { it.allViewed } }
    var hiddenOpen by rememberSaveable { mutableStateOf(false) }
    // the person being asked about; hiding or showing again is confirmed first
    var asking by remember { mutableStateOf<ContactStatusGroup?>(null) }
    asking?.let { group ->
        val isHidden = statusPerson(group.senderJid) in hiddenSenders
        val name = group.senderName.ifBlank { group.senderJid.substringBefore("@") }
        ConfirmDialog(
            title = stringResource(if (isHidden) R.string.ui_unhide_status_title else R.string.ui_hide_status_title, name),
            text = stringResource(if (isHidden) R.string.ui_unhide_status_body else R.string.ui_hide_status_body),
            confirmLabel = stringResource(if (isHidden) R.string.ui_unhide else R.string.ui_hide),
            onConfirm = { onSetHidden(group.senderJid, !isHidden); asking = null },
            onDismiss = { asking = null }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)
    ) {
        item(key = "status-title") { SectionHeader(stringResource(R.string.ui_status)) }
        item(key = "status-row") {
            LazyRow(
                // sideways drags and flings stay in the row, even at its ends, so they never turn the tab
                modifier = Modifier.nestedScroll(keepSidewaysScroll),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "mine") {
                    MyStatusCard(
                        myStatuses = myStatuses,
                        views = myStatuses.sumOf { viewerCounts[it.id] ?: 0 },
                        posting = posting > 0,
                        avatar = ownAvatar,
                        name = ownName,
                        onClick = { origin -> if (myStatuses.isEmpty()) onCompose() else onOpenMyStatus(origin) }
                    )
                }
                items(ordered, key = { it.senderJid }) { group ->
                    // a status poster's address can carry a device number that the saved photo doesn't
                    val person = group.senderJid.replace(Regex(":\\d+@"), "@")
                    val photo = avatars[person] ?: avatars[group.senderJid]
                    // fetched the first time someone's card is shown without a photo
                    LaunchedEffect(person, photo == null) { if (photo == null) onAvatarNeeded(person) }
                    ContactStatusCard(group, photo, onLongClick = { asking = group }) { origin -> onOpenContactGroup(group, origin) }
                }
            }
        }

        if (hiddenGroups.isNotEmpty()) {
            item(key = "hidden-header") {
                HiddenHeader(hiddenGroups.size, hiddenOpen) { hiddenOpen = !hiddenOpen }
            }
            if (hiddenOpen) itemsIndexed(hiddenGroups, key = { _, g -> "hidden-${g.senderJid}" }) { index, group ->
                val person = statusPerson(group.senderJid)
                HiddenStatusRow(
                    group, avatars[person] ?: avatars[group.senderJid], index == 0, index == hiddenGroups.lastIndex,
                    onOpen = { origin -> onOpenContactGroup(group, origin) },
                    onUnhide = { asking = group },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item(key = "channels-title") {
            SectionHeader(stringResource(R.string.ui_channels), Modifier.padding(top = 24.dp)) {
                FilledTonalIconButton(onClick = onAddChannel) {
                    Icon(Icons.Filled.Add, stringResource(R.string.channel_add))
                }
            }
        }
        if (channelsLoaded && channels.isEmpty()) item(key = "channels-empty") {
            Text(
                stringResource(R.string.ui_no_x_yet, stringResource(R.string.ui_channels).lowercase()),
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        itemsIndexed(channels, key = { _, c -> "channel-${c.id}" }) { index, channel ->
            ChannelRow(channel, index == 0, index == channels.lastIndex) { onOpenChannel(channel) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        action?.invoke()
    }
}

private val keepSidewaysScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

private val StatusCardWidth = 98.dp
private val StatusCardHeight = 168.dp

/** The backdrop of a status card: the status's own picture or colour, with a scrim for the name. */
@Composable
private fun StatusCardFrame(
    status: StatusEntity?,
    label: String,
    dimmed: Boolean,
    contentDescription: String,
    onClick: (Offset) -> Unit,
    onLongClick: (() -> Unit)? = null,
    topStart: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val thumb = remember(status?.id) {
        status?.thumbnail?.takeIf { it.isNotEmpty() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val fill = when {
        status == null -> cs.secondaryContainer
        status.mediaType == "text" || status.mediaType == "voice" ->
            if (status.backgroundColor == 0L) cs.tertiaryContainer else Color(status.backgroundColor.toInt()).copy(alpha = 1f)
        else -> cs.surfaceContainerHigh
    }
    // M3E shape morph: the card's corners tighten while pressed and spring back
    // where the card is on screen, so the viewer can open out of it
    var center by remember { mutableStateOf(Offset.Unspecified) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 16.dp else 28.dp, spatialFast(), label = "status-corner")
    Box(
        Modifier
            .size(StatusCardWidth, StatusCardHeight)
            .onGloballyPositioned { center = it.boundsInWindow().center }
            .clip(RoundedCornerShape(corner))
            .background(fill)
            .combinedClickable(
                interactionSource = src, indication = LocalIndication.current,
                role = Role.Button, onClickLabel = contentDescription,
                onLongClickLabel = onLongClick?.let { stringResource(R.string.ui_hide) },
                onLongClick = onLongClick
            ) { onClick(center) }
    ) {
        if (thumb != null) Image(
            thumb, null, Modifier.fillMaxSize().alpha(if (dimmed) 0.7f else 1f), contentScale = ContentScale.Crop
        )
        if (status != null && status.mediaType == "text" && status.text.isNotBlank()) Text(
            status.text,
            Modifier.align(Alignment.Center).padding(horizontal = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
        )
        Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { topStart() }
        Text(
            label,
            Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MyStatusCard(
    myStatuses: List<StatusEntity>, views: Int, posting: Boolean, avatar: String?, name: String, onClick: (Offset) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val label = stringResource(R.string.ui_my_status)
    val detail = when {
        posting -> stringResource(R.string.ui_posting_status)
        myStatuses.isEmpty() -> stringResource(R.string.ui_tap_to_add_status_update)
        else -> stringResource(
            R.string.ui_status_summary,
            pluralStringResource(R.plurals.ui_status_updates, myStatuses.size, myStatuses.size),
            pluralStringResource(R.plurals.ui_status_views, views, views)
        )
    }
    StatusCardFrame(myStatuses.lastOrNull(), label, false, "$label. $detail", onClick) {
        // your own profile photo, with a badge that adds an update (or shows one is on its way)
        Box(Modifier.size(44.dp)) {
            StatusAvatar(avatar, name.ifBlank { label }, myStatuses.map { false }, 44.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(cs.primary),
                contentAlignment = Alignment.Center
            ) {
                if (posting) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = cs.onPrimary)
                else Icon(Icons.Filled.Add, stringResource(R.string.ui_add_status), tint = cs.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun ContactStatusCard(
    group: ContactStatusGroup, avatar: String?, onLongClick: () -> Unit, onClick: (Offset) -> Unit
) {
    val context = LocalContext.current
    val name = group.senderName.ifBlank { group.senderJid.substringBefore("@") }
    val time = TimeFormatter.relative(context, group.latest.timestamp * 1000L)
    // a card's picture shows the first update not yet seen, else the latest
    val cover = group.statuses.firstOrNull { !it.viewed } ?: group.latest
    StatusCardFrame(cover, name, group.allViewed, "$name, $time", onClick, onLongClick) {
        StatusAvatar(avatar, name, group.statuses.map { it.viewed }, 44.dp)
    }
}

/** A pill that opens and closes the list of hidden people. */
@Composable
private fun HiddenHeader(count: Int, open: Boolean, onToggle: () -> Unit) {
    val corner by animateDpAsState(if (open) 16.dp else 28.dp, spatialFast(), label = "hidden-corner")
    val turn by animateFloatAsState(if (open) 180f else 0f, spatialFast(), label = "hidden-chevron")
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.VisibilityOff, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.ui_hidden_statuses, count),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium
            )
            Icon(Icons.Filled.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn })
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HiddenStatusRow(
    group: ContactStatusGroup,
    avatar: String?,
    first: Boolean,
    last: Boolean,
    onOpen: (Offset) -> Unit,
    onUnhide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val name = group.senderName.ifBlank { group.senderJid.substringBefore("@") }
    var center by remember { mutableStateOf(Offset.Unspecified) }
    val top = if (first) 20.dp else 4.dp
    val bottom = if (last) 20.dp else 4.dp
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = cs.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp)
            .onGloballyPositioned { center = it.boundsInWindow().center }
    ) {
        ListItem(
            headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(TimeFormatter.relative(context, group.latest.timestamp * 1000L)) },
            leadingContent = {
                Box(Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape())) {
                    Avatar(avatar, 52.dp, fallback = AvatarFallback.Initial(name))
                }
            },
            trailingContent = {
                FilledTonalIconButton(onClick = onUnhide) {
                    Icon(Icons.Filled.Visibility, stringResource(R.string.ui_unhide))
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(role = Role.Button) { onOpen(center) }
        )
    }
}

@Composable
private fun ChannelRow(channel: ChatItem, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val outer = 20.dp
    val inner = 4.dp
    val top = if (first) outer else inner
    val bottom = if (last) outer else inner
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = cs.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp)
    ) {
        ListItem(
            headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text(channel.lastMessage, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingContent = {
                Avatar(channel.avatarPath, 52.dp, fallback = AvatarFallback.Initial(channel.name))
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (channel.timestampMs > 0) Text(
                        TimeFormatter.chatList(context, channel.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (channel.unread > 0) cs.primary else cs.onSurfaceVariant
                    )
                    if (channel.unread > 0) Badge(containerColor = cs.primary, contentColor = cs.onPrimary) {
                        Text(channel.unread.toString())
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
        )
    }
}

/** A profile photo inside a ring with one segment per status: bright until seen, then muted. */
@Composable
private fun StatusAvatar(image: String?, name: String, viewed: List<Boolean>, size: Dp) {
    val fresh = MaterialTheme.colorScheme.primary
    val seen = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (viewed.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val gap = if (viewed.size > 1) 10f else 0f
            val sweep = 360f / viewed.size
            viewed.forEachIndexed { i, isSeen ->
                drawArc(
                    color = if (isSeen) seen else fresh,
                    startAngle = -90f + i * sweep + gap / 2,
                    sweepAngle = sweep - gap,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(this.size.width - stroke, this.size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Avatar(image = image, size = size - 10.dp, shape = androidx.compose.foundation.shape.CircleShape, fallback = AvatarFallback.Initial(name))
    }
}

@Composable
internal fun relativeTime(seconds: Long): String = TimeFormatter.relative(LocalContext.current, seconds * 1000L)

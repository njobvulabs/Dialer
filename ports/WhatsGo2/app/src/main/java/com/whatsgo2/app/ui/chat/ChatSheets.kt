package com.whatsgo2.app.ui.chat

import android.text.format.DateUtils
import android.content.Intent
import androidx.compose.runtime.saveable.rememberSaveable

import com.whatsgo2.app.ui.components.AvatarFallback

import com.whatsgo2.app.ui.components.rememberExistingPath

import com.whatsgo2.app.ui.components.Avatar

import com.whatsgo2.app.ui.components.ConfirmDialog
import com.whatsgo2.app.R

import com.whatsgo2.app.ui.TimeFormatter
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import com.whatsgo2.app.ui.theme.spatialFast
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.ui.chat.models.ChatProfile
import com.whatsgo2.app.ui.chat.models.MediaOption
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.produceState
import androidx.compose.runtime.produceState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.whatsgo2.app.core.db.ChannelEntity
import java.util.Locale
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import java.util.Date
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.whatsgo2.app.ui.theme.Corner
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

private class TileCorners(val topStart: Dp, val topEnd: Dp, val bottomEnd: Dp, val bottomStart: Dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPickerSheet(onDismiss: () -> Unit, offerPoll: Boolean = true, onOptionSelected: (MediaOption) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val animateIn = remember {
        android.provider.Settings.Global.getFloat(
            context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) > 0f
    }

    // Location and contact have no sending flow yet, so they are not offered.
    val offered = listOfNotNull(
        MediaOption.CAMERA, MediaOption.GALLERY, MediaOption.STICKER, MediaOption.DOCUMENT, MediaOption.AUDIO,
        MediaOption.POLL.takeIf { offerPoll }
    )
    val rows: List<List<MediaOption>> = offered.chunked(if (LocalDensity.current.fontScale > 1.3f) 1 else 2)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.systemBars },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(cs.onSurfaceVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).semantics { heading() }) {
                Text(
                    text = stringResource(R.string.ui_attach),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = cs.primary
                )
                Text(
                    text = stringResource(R.string.ui_send_something),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
            }
            Spacer(Modifier.height(16.dp))

            // Tiles sit 2dp apart: large outer corners, small inner corners.
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                var enterIndex = 0
                rows.forEachIndexed { r, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        row.forEachIndexed { c, option ->
                            val first = c == 0
                            val last = c == row.lastIndex
                            val top = r == 0
                            val bottom = r == rows.lastIndex
                            val outer = Corner.Large
                            val inner = Corner.Tight
                            ActionTile(
                                option = option,
                                enterIndex = enterIndex++,
                                animateIn = animateIn,
                                corners = TileCorners(
                                    topStart = if (top && first) outer else inner,
                                    topEnd = if (top && last) outer else inner,
                                    bottomEnd = if (bottom && last) outer else inner,
                                    bottomStart = if (bottom && first) outer else inner
                                ),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOptionSelected(option)
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(
    option: MediaOption,
    enterIndex: Int,
    animateIn: Boolean,
    corners: TileCorners,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // Shape morph on press: the tile's corners and the icon seat tighten, then spring back.
    val press by animateFloatAsState(if (pressed) 1f else 0f, spatialFast(), label = "tile-press")

    // Staggered entrance: one spatial spring per tile, GPU-only (graphicsLayer).
    val enter = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enter.value < 1f) {
            delay(enterIndex * 40L)
            enter.animateTo(1f, spatialFast())
        }
    }

    fun corner(base: Dp): Dp = lerpDp(base, Corner.Tight, press).coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(
        topStart = corner(corners.topStart), topEnd = corner(corners.topEnd),
        bottomEnd = corner(corners.bottomEnd), bottomStart = corner(corners.bottomStart)
    )
    val seatSize = 48.dp
    val seatShape = RoundedCornerShape(lerpDp(seatSize / 2, 14.dp, press).coerceAtLeast(0.dp))

    val seat: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(seatSize)
                .clip(seatShape)
                .background(option.color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            // the label next to it names the action, so the icon is decorative
            Icon(option.icon, contentDescription = null, tint = option.color, modifier = Modifier.size(24.dp))
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val p = enter.value
                alpha = (p * 3f).coerceIn(0f, 1f)
                val sc = 0.85f + 0.15f * p
                scaleX = sc
                scaleY = sc
            }
            .clip(shape)
            .background(cs.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            seat()
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(option.labelRes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val TimerChoices = listOf(0L, 86_400L, 604_800L, 7_776_000L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatProfileSheet(
    profile: ChatProfile,
    ephemeralSeconds: Long,
    isBlocked: Boolean,
    onSetDisappearing: (Long) -> Unit,
    onSetBlocked: (Boolean) -> Unit,
    onOpenPhoto: () -> Unit,
    onDismiss: () -> Unit,
    fetchAbout: suspend () -> String
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val about by produceState(initialValue = "", key1 = profile.name) { value = fetchAbout() }
    var showTimer by rememberSaveable { mutableStateOf(false) }
    var showBlockConfirm by rememberSaveable { mutableStateOf(false) }
    val hasPhoto = rememberExistingPath(profile.avatarPath) != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.systemBars },
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp, bottom = 8.dp).width(32.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(cs.onSurfaceVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp)
        ) {
            // ---- hero: one tonal card, one focal avatar ----
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Corner.ExtraLarge),
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HeroAvatar(profile, dimmed = isBlocked, clickable = hasPhoto, onClick = onOpenPhoto)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (profile.phone.isNotBlank()) {
                        Text(
                            profile.phone,
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.onPrimaryContainer.copy(alpha = 0.75f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (isBlocked) {
                        Spacer(Modifier.height(12.dp))
                        Surface(shape = CircleShape, color = cs.error, contentColor = cs.onError) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Block, null, Modifier.size(14.dp))
                                Text(stringResource(R.string.ui_blocked), style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            }
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.ui_chat))
            GroupRow(
                icon = Icons.Filled.Info, title = stringResource(R.string.ui_about),
                subtitle = about.ifBlank { stringResource(R.string.ui_hey_there_i_am_using_whatsgo) },
                position = 0, count = 2
            )
            Spacer(Modifier.height(2.dp))
            GroupRow(
                icon = Icons.Filled.Timer, title = stringResource(R.string.ui_disappearing_messages_2),
                subtitle = timerLabel(androidx.compose.ui.platform.LocalContext.current.resources, ephemeralSeconds),
                position = 1, count = 2,
                onClick = { showTimer = true }
            ) { Icon(Icons.Filled.ChevronRight, null, tint = cs.onSurfaceVariant) }

            SectionLabel(stringResource(R.string.ui_privacy))
            GroupRow(
                icon = if (isBlocked) Icons.Filled.LockOpen else Icons.Filled.Block,
                title = if (isBlocked) stringResource(R.string.ui_unblock_x, profile.name) else stringResource(R.string.ui_block_x_2, profile.name),
                subtitle = if (isBlocked) stringResource(R.string.ui_allow_messages_and_calls_again) else stringResource(R.string.ui_stop_messages_and_calls),
                position = 0, count = 1, danger = !isBlocked,
                onClick = { if (isBlocked) onSetBlocked(false) else showBlockConfirm = true }
            )
        }
    }

    if (showTimer) {
        DisappearingSheet(
            current = ephemeralSeconds,
            onPick = { showTimer = false; onSetDisappearing(it) },
            onDismiss = { showTimer = false }
        )
    }

    if (showBlockConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.ui_block_x, profile.name),
            text = stringResource(R.string.ui_blocked_contacts_can_t_message_or_call_you_you_can),
            confirmLabel = stringResource(R.string.ui_block),
            icon = Icons.Filled.Block,
            destructive = true,
            onConfirm = { showBlockConfirm = false; onSetBlocked(true) },
            onDismiss = { showBlockConfirm = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisappearingSheet(current: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.systemBars }
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 8.dp).semantics { heading() }) {
                Text(stringResource(R.string.ui_disappearing_messages), style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = cs.primary)
                Text(stringResource(R.string.ui_messages_vanish_after), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
            }
            Text(
                stringResource(R.string.ui_applies_to_new_messages_in_this),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
            Spacer(Modifier.height(8.dp))
            TimerChoices.forEachIndexed { i, secs ->
                if (i > 0) Spacer(Modifier.height(2.dp))
                val selected = secs == current
                GroupRow(
                    icon = if (secs == 0L) Icons.Filled.TimerOff else Icons.Filled.Timer,
                    title = timerLabel(androidx.compose.ui.platform.LocalContext.current.resources, secs),
                    subtitle = "",
                    position = i, count = TimerChoices.size,
                    selected = selected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPick(secs)
                    }
                ) { if (selected) Icon(Icons.Filled.Check, stringResource(R.string.ui_selected)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun GroupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    position: Int,
    count: Int,
    selected: Boolean = false,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val top by animateDpAsState(
        if (pressed) Corner.Medium else if (position == 0) Corner.Large else Corner.Tight,
        spatialFast(), label = "row-top"
    )
    val bottom by animateDpAsState(
        if (pressed) Corner.Medium else if (position == count - 1) Corner.Large else Corner.Tight,
        spatialFast(), label = "row-bottom"
    )
    val t = top.coerceAtLeast(0.dp)
    val b = bottom.coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(topStart = t, topEnd = t, bottomEnd = b, bottomStart = b)

    val container = if (selected) cs.secondaryContainer else cs.surfaceContainerHigh
    val tint = when { danger -> cs.error; selected -> cs.onSecondaryContainer; else -> cs.primary }
    val textColor = when { danger -> cs.error; selected -> cs.onSecondaryContainer; else -> cs.onSurface }

    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(shape).background(container)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = src, indication = LocalIndication.current,
                    role = Role.Button, onClick = onClick
                ) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = textColor)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = if (danger) cs.error.copy(alpha = 0.8f) else cs.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            CompositionLocalProvider(LocalContentColor provides textColor) { trailing() }
        }
    }
}

@Composable
private fun HeroAvatar(profile: ChatProfile, dimmed: Boolean, clickable: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) Corner.ExtraLarge else 56.dp, spatialFast(), label = "hero-avatar")
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Box(Modifier.size(112.dp)) {
        Box(
            Modifier.fillMaxSize().clip(shape)
                .background(cs.surfaceContainerHighest)
                .then(
                    if (clickable) Modifier.clickable(
                        interactionSource = src, indication = LocalIndication.current,
                        role = Role.Button, onClickLabel = stringResource(R.string.ui_view_profile_photo), onClick = onClick
                    ) else Modifier
                )
                .graphicsLayer { alpha = if (dimmed) 0.5f else 1f },
            contentAlignment = Alignment.Center
        ) {
            Avatar(
                image = profile.avatarPath, size = 112.dp, shape = shape,
                container = cs.surfaceContainerHighest, content = cs.onSurfaceVariant
            )
        }
        if (clickable) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).size(32.dp),
                shape = CircleShape, color = cs.primary, contentColor = cs.onPrimary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Fullscreen, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun BlockedBar(name: String, onUnblock: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surfaceContainer, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.ui_you_blocked_x, name),
                style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = onUnblock) { Text(stringResource(com.whatsgo2.app.R.string.ui_unblock)) }
        }
    }
}

@Composable
private fun ProfileActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(if (isPressed) 0.98f else 1f)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainer,
        tonalElevation = if (isPressed) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cs.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    letterSpacing = 0.2.sp
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0).replace(".0K", "K")
    else -> n.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelProfileSheet(
    name: String,
    avatarPath: String?,
    channel: ChannelEntity?,
    onSetMuted: (Boolean) -> Unit,
    /** Unfollows the channel, or with true deletes it. */
    onLeave: (delete: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = cs.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.systemBars },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(cs.onSurfaceVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(cs.primaryContainer).padding(3.dp),
                contentAlignment = Alignment.Center
            ) {
                Avatar(
                    image = avatarPath, size = 90.dp, shape = CircleShape,
                    fallback = AvatarFallback.Glyph(Icons.Filled.Campaign),
                    container = cs.onPrimaryContainer.copy(alpha = 0.1f), content = cs.onPrimaryContainer
                )
            }


            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (channel?.verified == true) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = stringResource(com.whatsgo2.app.R.string.ui_verified),
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = if (channel != null) stringResource(R.string.ui_channel_x_followers, formatCount(channel.subscribers)) else stringResource(R.string.ui_channel),
                fontSize = 14.sp,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(28.dp))

            ExpandableInfoCard(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.ui_description),
                text = channel?.description?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_no_description)
            )

            Spacer(Modifier.height(12.dp))

            ProfileActionCard(
                icon = Icons.Filled.People,
                title = stringResource(R.string.ui_followers),
                subtitle = channel?.subscribers?.let { String.format(Locale.US, "%,d", it) } ?: "—",
                onClick = { }
            )

            if (channel != null) ChannelSettings(channel, onSetMuted, onLeave)
        }
    }
}

@Composable
private fun ColumnScope.ChannelSettings(
    channel: ChannelEntity,
    onSetMuted: (Boolean) -> Unit,
    onLeave: (delete: Boolean) -> Unit
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    var confirmLeave by rememberSaveable { mutableStateOf(false) }

    Spacer(Modifier.height(12.dp))
    ProfileActionCard(
        icon = if (channel.muted) Icons.Filled.NotificationsOff else Icons.Filled.Notifications,
        title = stringResource(R.string.ui_notifications),
        subtitle = stringResource(if (channel.muted) R.string.channel_muted_tap else R.string.channel_unmuted_tap),
        onClick = { onSetMuted(!channel.muted) }
    )

    if (channel.invite.isNotBlank()) {
        val link = "https://whatsapp.com/channel/${channel.invite}"
        Spacer(Modifier.height(12.dp))
        ProfileActionCard(
            icon = Icons.Filled.Share,
            title = stringResource(R.string.channel_share_link),
            subtitle = link,
            onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                context.startActivity(Intent.createChooser(send, resources.getString(R.string.channel_share_link)))
            }
        )
    }

    val reactions = when (channel.reactions) {
        "all" -> R.string.channel_reactions_all
        "basic" -> R.string.channel_reactions_basic
        "none" -> R.string.channel_reactions_none
        "blocklist" -> R.string.channel_reactions_blocklist
        else -> null
    }
    if (reactions != null) {
        Spacer(Modifier.height(12.dp))
        ProfileActionCard(
            icon = Icons.Filled.EmojiEmotions,
            title = stringResource(R.string.channel_reactions),
            subtitle = stringResource(reactions),
            onClick = { }
        )
    }

    val role = when (channel.role) {
        "owner" -> R.string.channel_role_owner
        "admin" -> R.string.channel_role_admin
        "subscriber" -> R.string.channel_role_follower
        else -> null
    }
    if (role != null) {
        Spacer(Modifier.height(12.dp))
        ProfileActionCard(
            icon = Icons.Filled.Badge,
            title = stringResource(R.string.channel_your_role),
            subtitle = stringResource(role),
            onClick = { }
        )
    }

    if (channel.createdAt > 0) {
        Spacer(Modifier.height(12.dp))
        ProfileActionCard(
            icon = Icons.Filled.CalendarToday,
            title = stringResource(R.string.channel_created),
            subtitle = DateUtils.formatDateTime(
                context, channel.createdAt * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
            ),
            onClick = { }
        )
    }

    Spacer(Modifier.height(20.dp))
    OutlinedButton(
        onClick = { confirmLeave = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    ) {
        Text(stringResource(if (channel.isOwner) R.string.channel_delete else R.string.channel_unfollow))
    }

    if (confirmLeave) {
        val delete = channel.isOwner
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = {
                Text(stringResource(if (delete) R.string.channel_delete_title else R.string.channel_unfollow_title, channel.name))
            },
            text = { Text(stringResource(if (delete) R.string.channel_delete_body else R.string.channel_unfollow_body)) },
            confirmButton = {
                TextButton(
                    onClick = { confirmLeave = false; onLeave(delete) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(if (delete) R.string.channel_delete else R.string.channel_unfollow)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.ui_cancel)) }
            }
        )
    }
}

internal fun timerLabel(res: android.content.res.Resources, sec: Long): String = when {
    sec <= 0L -> res.getString(R.string.ui_off)
    sec <= 86_400L -> res.getString(R.string.ui_24_hours)
    sec <= 604_800L -> res.getString(R.string.ui_7_days)
    sec <= 7_776_000L -> res.getString(R.string.ui_90_days)
    else -> (sec / 86_400L).toInt().let { res.getQuantityString(R.plurals.ui_days, it, it) }
}


private const val DESC_CHAR_LIMIT = 140
private const val DESC_COLLAPSED_LINES = 3

@Composable
private fun ExpandableInfoCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    text: String,
    footer: String = ""
) {
    val cs = MaterialTheme.colorScheme
    var expanded by remember(text) { mutableStateOf(false) }
    val isLong = text.length > DESC_CHAR_LIMIT || text.count { it == '\n' } >= DESC_COLLAPSED_LINES

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(if (isLong) Modifier.clickable(role = Role.Button) { expanded = !expanded } else Modifier),
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = cs.primary, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).animateContentSize()) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
                Text(
                    text = text,
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = if (isLong && !expanded) DESC_COLLAPSED_LINES else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (isLong) {
                    Text(
                        text = if (expanded) stringResource(R.string.ui_show_less) else stringResource(R.string.ui_read_more),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (footer.isNotBlank()) {
                    Text(
                        text = footer,
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}
package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.call.DigitRollText
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import com.whatsgo2.app.ui.chat.models.ReactionChip
import com.whatsgo2.app.ui.chat.models.StickerChip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.db.OWN_REACTOR
import com.whatsgo2.app.core.db.ReactionDao
import com.whatsgo2.app.core.db.StickerEntity
import androidx.compose.ui.res.painterResource
import com.whatsgo2.app.core.db.StickerReactionDao
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.flow.Flow

/** The reactions offered first, as in WhatsApp. */
internal val QuickReactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

/**
 * The reactions on a message, as one pill under its bubble. Tapping it shows who reacted. The pill
 * springs in and out, a new emoji drops into it, and it bumps when the count changes.
 */
@Composable
internal fun ReactionChips(
    reactions: List<ReactionChip>, onClick: () -> Unit, modifier: Modifier = Modifier,
    stickers: List<StickerChip> = emptyList()
) {
    val reduced = rememberReducedMotion()
    // the last ones are kept, so there is something to show while the pill leaves
    var shown by remember { mutableStateOf(reactions) }
    var shownStickers by remember { mutableStateOf(stickers) }
    if (reactions.isNotEmpty() || stickers.isNotEmpty()) {
        shown = reactions
        shownStickers = stickers
    }
    AnimatedVisibility(
        visible = reactions.isNotEmpty() || stickers.isNotEmpty(),
        enter = if (reduced) fadeIn(effectsDefault())
        else scaleIn(spatialFast(), initialScale = 0.3f) + fadeIn(effectsDefault()) + expandVertically(spatialDefault()),
        exit = if (reduced) fadeOut(effectsFast())
        else scaleOut(spatialDefault(), targetScale = 0.3f) + fadeOut(effectsDefault()) + shrinkVertically(spatialDefault())
    ) {
        ReactionPill(shown, shownStickers, reduced, onClick, modifier)
    }
}

@Composable
private fun ReactionPill(reactions: List<ReactionChip>, stickers: List<StickerChip>, reduced: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val total = reactions.sumOf { it.count } + stickers.size
    val label = pluralStringResource(R.plurals.ui_reactions_count, total, total) + ": " +
        reactions.joinToString(" ") { it.emoji }
    // what was there when first drawn doesn't animate, so scrolling past stays still
    val first = remember { reactions.map { it.emoji }.toSet() to total }
    val bump = remember { Animatable(1f) }
    var counted by remember { mutableIntStateOf(first.second) }
    LaunchedEffect(total) {
        if (total != counted) {
            counted = total
            if (!reduced) {
                bump.snapTo(1.18f)
                bump.animateTo(1f, spatialFast())
            }
        }
    }
    val pill = RoundedCornerShape(50)
    val emojiCount = reactions.sumOf { it.count }
    // no clipping here: an arriving emoji starts larger than the pill
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = bump.value; scaleY = bump.value }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .animateContentSize(spatialDefault()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // stickers stand on their own, with nothing drawn around them: one of each picture
        val pictures = stickers.distinctBy { it.stickerId }.take(4)
        pictures.forEach { sticker ->
            key(sticker.stickerId) { StickerImage(sticker.path, Modifier.size(40.dp).rotate(5f)) }
        }
        if (stickers.size > 1 && stickers.size > pictures.size) DigitRollText(
            "${stickers.size}", MaterialTheme.typography.labelMedium, cs.onSurfaceVariant
        )
        if (reactions.isNotEmpty()) Row(
            Modifier.border(2.dp, cs.surface, pill).background(cs.surfaceContainerHighest, pill)
                .heightIn(min = 28.dp).padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            reactions.take(3).forEach { reaction ->
                key(reaction.emoji) { ArrivingEmoji(reaction.emoji, still = reduced || reaction.emoji in first.first) }
            }
            if (emojiCount > 1) DigitRollText("$emojiCount", MaterialTheme.typography.labelMedium, cs.onSurfaceVariant,
                Modifier.padding(start = 2.dp))
        }
    }
}

/** An emoji that falls into place from above, larger than life, unless it is [still]. */
@Composable
private fun ArrivingEmoji(emoji: String, still: Boolean) {
    val arrived = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { arrived.animateTo(1f, spatialDefault()) }
    Text(
        emoji, fontSize = 15.sp,
        modifier = Modifier.graphicsLayer {
            val left = 1f - arrived.value
            scaleX = 1f + 1.6f * left
            scaleY = 1f + 1.6f * left
            translationY = -28.dp.toPx() * left
            rotationZ = -30f * left
            alpha = (arrived.value * 2f).coerceIn(0f, 1f)
        }
    )
}

/** Six quick reactions and a button for the rest, shown while one message is selected. */
@Composable
internal fun QuickReactionBar(
    current: String?,
    onReact: (String) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    emojis: List<String> = QuickReactions
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Surface(shape = RoundedCornerShape(50), color = cs.surfaceContainerHigh, shadowElevation = 6.dp, modifier = modifier) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            emojis.forEach { emoji ->
                val chosen = emoji == current
                val grow by animateFloatAsState(if (chosen) 1.15f else 1f, spatialFast(), label = "reaction")
                val name = stringResource(if (chosen) R.string.ui_remove_reaction_x else R.string.ui_react_with_x, emoji)
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (chosen) cs.primaryContainer else Color.Transparent)
                        .clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onReact(emoji)
                        }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center
                ) { Text(emoji, fontSize = 24.sp, modifier = Modifier.scale(grow)) }
            }
            IconButton(onClick = onMore) { Icon(Icons.Filled.Add, stringResource(R.string.ui_more_reactions)) }
        }
    }
}

/** The round button for reacting with a sticker, shown across from the held message. */
@Composable
internal fun StickerReactionButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = CircleShape, color = cs.surfaceContainerHigh, shadowElevation = 6.dp,
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_sticker_add), stringResource(R.string.ui_react_with_sticker))
        }
    }
}

@Composable
private fun AnyEmojiField(onPick: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val emoji = text.trim()
    val valid = isSingleEmoji(emoji)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(32) },
            modifier = Modifier.weight(1f), singleLine = true,
            isError = emoji.isNotEmpty() && !valid,
            label = { Text(stringResource(R.string.ui_any_emoji)) },
            supportingText = { if (emoji.isNotEmpty() && !valid) Text(stringResource(R.string.ui_enter_one_emoji)) },
            shape = MaterialTheme.shapes.large
        )
        FilledIconButton(onClick = { onPick(emoji) }, enabled = valid, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Check, stringResource(R.string.ui_react))
        }
    }
}

/** The sticker library, to react with one. Favourites come first, then recent and received ones. */
@Composable
internal fun StickerReactionSheet(
    stickers: List<StickerEntity>,
    soundStickerIds: Set<String>,
    onDownload: (StickerEntity) -> Unit,
    onPick: (StickerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Text(
            stringResource(R.string.ui_react_with_sticker),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() }
        )
        if (stickers.isEmpty()) Text(
            stringResource(R.string.ui_no_stickers_to_react),
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)
        )
        else LazyVerticalGrid(
            GridCells.Adaptive(76.dp), Modifier.fillMaxWidth().heightIn(max = 420.dp),
            contentPadding = PaddingValues(12.dp)
        ) {
            items(stickers, key = { it.id }) { sticker ->
                LaunchedEffect(sticker.id) { if (sticker.localPath == null) onDownload(sticker) }
                val name = stringResource(R.string.ui_react_with_sticker)
                Box(
                    Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.large)
                        .clickable(role = Role.Button, onClickLabel = name) { onPick(sticker) }
                        .padding(4.dp)
                ) {
                    StickerImage(sticker.localPath, Modifier.fillMaxSize())
                    if (sticker.id in soundStickerIds) Icon(
                        Icons.AutoMirrored.Filled.VolumeUp, null,
                        Modifier.align(Alignment.BottomStart).size(18.dp), tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/** Every emoji, for a reaction that isn't one of the quick six. */
@Composable
internal fun ReactionPickerSheet(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    /** Adds a field for any emoji the keyboard has, beyond the ones listed. */
    allowAnyEmoji: Boolean = false
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Text(
            stringResource(R.string.ui_react_with),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() }
        )
        if (allowAnyEmoji) AnyEmojiField(onPick)
        LazyVerticalGrid(
            GridCells.Adaptive(52.dp), Modifier.fillMaxWidth().heightIn(max = 360.dp),
            contentPadding = PaddingValues(12.dp)
        ) {
            items(EMOJIS) { e ->
                Box(
                    Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = e) { onPick(e) },
                    contentAlignment = Alignment.Center
                ) { Text(e, fontSize = 28.sp) }
            }
        }
    }
}

/** One line of the reactions sheet: an emoji or a sticker, from one person. */
private data class ReactionLine(
    val key: String, val reactorJid: String, val name: String, val avatarPath: String?, val timestamp: Long,
    val emoji: String? = null, val sticker: StickerReactionDao.Row? = null
)

/** Who reacted to a message. Your own rows can be tapped to take that reaction away. */
@Composable
internal fun ReactionsSheet(
    reactions: Flow<List<ReactionDao.Row>>,
    onRemoveMine: () -> Unit,
    onDismiss: () -> Unit,
    stickers: Flow<List<StickerReactionDao.Row>>,
    onRemoveSticker: (String) -> Unit,
    onPlaySticker: (String) -> Unit
) {
    val context = LocalContext.current
    val rows by reactions.collectAsStateWithLifecycle(initialValue = null)
    val stickerRows by stickers.collectAsStateWithLifecycle(initialValue = null)
    val you = stringResource(R.string.ui_you)
    AppBottomSheet(onDismiss = onDismiss) {
        val emojiRows = rows
        val pictureRows = stickerRows
        val list = if (emojiRows == null || pictureRows == null) null else (
            emojiRows.map { ReactionLine("e" + it.reactorJid, it.reactorJid, it.name, it.avatarPath, it.timestamp, emoji = it.emoji) } +
                pictureRows.map { ReactionLine("s" + it.reactionId, it.reactorJid, it.name, it.avatarPath, it.timestamp, sticker = it) }
            ).sortedByDescending { it.timestamp }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                if (list == null) stringResource(R.string.ui_reactions)
                else pluralStringResource(R.plurals.ui_reactions_count, list.size, list.size),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp).semantics { heading() }
            )
            when {
                list == null -> CircularProgressIndicator(Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                list.isEmpty() -> Text(stringResource(R.string.ui_no_reactions), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(list, key = { _, r -> r.key }) { i, row ->
                        val mine = row.reactorJid == OWN_REACTOR
                        val name = when {
                            mine -> you
                            row.name.isNotBlank() -> row.name
                            else -> PhoneFormatter.format(context, row.reactorJid)
                        }
                        val top = if (i == 0) 20.dp else 4.dp
                        val bottom = if (i == list.lastIndex) 20.dp else 4.dp
                        Surface(
                            shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            ListItem(
                                headlineContent = { Text(name, maxLines = 1) },
                                supportingContent = {
                                    Text(
                                        if (mine) stringResource(R.string.ui_tap_to_remove)
                                        else TimeFormatter.relative(context, row.timestamp * 1000L)
                                    )
                                },
                                leadingContent = { Avatar(if (mine) null else row.avatarPath, 40.dp, fallback = AvatarFallback.Initial(name)) },
                                trailingContent = {
                                    val sticker = row.sticker
                                    if (sticker == null) Text(row.emoji.orEmpty(), fontSize = 24.sp)
                                    else Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (sticker.hasSound) IconButton(onClick = { onPlaySticker(sticker.stickerId) }) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.ui_play_sticker_sound))
                                        }
                                        StickerImage(sticker.stickerPath, Modifier.size(48.dp))
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = if (!mine) Modifier else Modifier.clickable(role = Role.Button) {
                                    val sticker = row.sticker
                                    if (sticker == null) onRemoveMine() else onRemoveSticker(sticker.reactionId)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

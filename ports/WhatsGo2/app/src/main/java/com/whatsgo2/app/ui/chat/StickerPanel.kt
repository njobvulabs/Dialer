package com.whatsgo2.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.db.StickerEntity
import com.whatsgo2.app.ui.components.FileCheck
import com.whatsgo2.app.ui.components.rememberFileCheck
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import kotlinx.coroutines.launch

enum class StickerPanelSection(val title: Int, val emptyText: Int, val emptyIcon: ImageVector) {
    FAVORITES(R.string.ui_favorites, R.string.sticker_empty_favorites, Icons.Filled.StarOutline),
    RECENT(R.string.ui_recent, R.string.sticker_empty_recent, Icons.Filled.History),
    RECEIVED(R.string.ui_received, R.string.sticker_empty_received, Icons.Filled.Download)
}

internal val EMOJIS = "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😍 🥰 😘 😋 😛 😝 😜 🤪 😎 🥳 😏 😒 😞 😔 😢 😭 😤 😠 🤯 😳 😱 😨 🤗 🤔 😐 🙄 😮 😴 👍 👎 👌 ✌️ 🤞 👋 🙏 💪 ❤️ 💔 🔥 ✨ ⭐ 🎉 👏".split(" ")

@Composable
fun EmojiStickerPanel(favorites: List<StickerEntity>, recent: List<StickerEntity>, received: List<StickerEntity>, soundStickerIds: Set<String>, panelSound: Pair<String, String>?, onSound: (StickerEntity, Boolean) -> Unit, onCancelSound: () -> Unit,
    onEmoji: (String) -> Unit, onSticker: (StickerEntity) -> Unit, onRemove: (StickerEntity, StickerPanelSection) -> Unit, onFavorite: (StickerEntity) -> Unit,
    onDownload: (StickerEntity) -> Unit, onEdit: (StickerEntity) -> Unit, showStickers: Boolean, onShowStickers: (Boolean) -> Unit,
    section: StickerPanelSection, onSection: (StickerPanelSection) -> Unit, emojiOnly: Boolean = false,
    failedStickerIds: Set<String> = emptySet(), goneStickerIds: Set<String> = emptySet()) {
    var selectedSticker by remember { mutableStateOf<Pair<StickerEntity, StickerPanelSection>?>(null) }
    fun showDetails(sticker: StickerEntity, from: StickerPanelSection) {
        selectedSticker = sticker to from
        if (sticker.id in soundStickerIds) onSound(sticker, true)
    }
    var expanded by remember { mutableStateOf(false) }
    val halfScreen = (LocalConfiguration.current.screenHeightDp / 2).dp
    val collapsedHeight = minOf(340.dp, maxOf(halfScreen * 0.8f, minOf(220.dp, halfScreen)))
    val panelHeight by animateDpAsState(if (expanded) halfScreen else collapsedHeight, spatialDefault(), label = "pickerHeight")
    val pager = rememberPagerState(initialPage = section.ordinal) { StickerPanelSection.entries.size }
    val latestOnSection by rememberUpdatedState(onSection)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { latestOnSection(StickerPanelSection.entries[it]) }
    }
    val scope = rememberCoroutineScope()
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(panelHeight),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (emojiOnly) Spacer(Modifier.weight(1f)) else ConnectedChoiceRow(
                    options = listOf(
                        ChoiceOption(stringResource(R.string.ui_emoji), Icons.Filled.EmojiEmotions),
                        ChoiceOption(stringResource(R.string.ui_stickers), Icons.Filled.StickyNote2)
                    ),
                    selectedIndex = if (showStickers) 1 else 0,
                    onSelect = { onShowStickers(it == 1) },
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                        contentDescription = stringResource(if (expanded) R.string.ui_collapse_picker else R.string.ui_expand_picker)
                    )
                }
            }
            AnimatedContent(
                targetState = showStickers,
                modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast()) },
                label = "pickerContent"
            ) { stickers ->
                if (!stickers) LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp)) {
                    items(EMOJIS) { e -> Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = e) { onEmoji(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 26.sp) } }
                } else Column(Modifier.fillMaxSize()) {
                    SecondaryTabRow(selectedTabIndex = pager.currentPage, containerColor = Color.Transparent, divider = {}) {
                        StickerPanelSection.entries.forEach { entry ->
                            Tab(
                                selected = pager.currentPage == entry.ordinal,
                                onClick = { scope.launch { pager.animateScrollToPage(entry.ordinal) } },
                                text = { Text(stringResource(entry.title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalPager(pager, Modifier.weight(1f)) { page ->
                        val shown = StickerPanelSection.entries[page]
                        val all = when (shown) {
                            StickerPanelSection.FAVORITES -> favorites
                            StickerPanelSection.RECENT -> recent
                            StickerPanelSection.RECEIVED -> received
                        }
                        // a gone sticker comes back if a chat has since supplied its file
                        val list = remember(all, goneStickerIds) {
                            if (shown == StickerPanelSection.FAVORITES) all
                            else all.filter { it.id !in goneStickerIds || !it.localPath.isNullOrBlank() }
                        }
                        if (list.isEmpty()) EmptyStickers(shown)
                        else LazyVerticalGrid(
                            GridCells.Adaptive(76.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(list, key = { it.id }) { s -> StickerCell(s, s.id in soundStickerIds, s.id in failedStickerIds, s.id in goneStickerIds, panelSound, onSound, onSticker, { showDetails(it, shown) }, onDownload) }
                        }
                    }
                }
            }
        }
    }
    selectedSticker?.let { (selected, from) ->
        // keyed so that each sticker gets its own sheet state
        key(selected.id) {
            DisposableEffect(Unit) { onDispose { onCancelSound() } }
            val sticker = (favorites + recent + received).firstOrNull { it.id == selected.id } ?: selected
            StickerDetailsSheet(
                path = sticker.localPath,
                soundId = if (sticker.id in soundStickerIds) panelSound?.takeIf { it.first == sticker.id }?.second ?: "panel:${sticker.id}" else null,
                onPlaySound = { onSound(sticker, false) },
                onDismiss = { selectedSticker = null }
            ) { close ->
                if (!sticker.isFavorite) {
                    StickerSheetButton(R.string.sticker_add_favorite, Icons.Filled.StarOutline) { close { onFavorite(sticker) } }
                }
                val removeLabel = when (from) {
                    StickerPanelSection.FAVORITES -> R.string.sticker_remove_favorite
                    StickerPanelSection.RECENT -> R.string.sticker_remove_recent
                    StickerPanelSection.RECEIVED -> R.string.sticker_remove_received
                }
                StickerSheetButton(removeLabel, Icons.Filled.Delete, removes = true) { close { onRemove(sticker, from) } }
                StickerSheetButton(
                    R.string.sticker_edit, Icons.Filled.Edit,
                    enabled = rememberFileCheck(sticker.localPath) is FileCheck.Present
                ) { close { onEdit(sticker) } }
            }
        }
    }
}

/** What a section shows before it has any stickers. */
@Composable
private fun EmptyStickers(section: StickerPanelSection) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(section.emptyIcon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(section.emptyText),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerCell(s: StickerEntity, hasSound: Boolean, failed: Boolean, gone: Boolean, panelSound: Pair<String, String>?, onSound: (StickerEntity, Boolean) -> Unit, onSticker: (StickerEntity) -> Unit, onDetails: (StickerEntity) -> Unit, onDownload: (StickerEntity) -> Unit) {
    val check = rememberFileCheck(s.localPath)
    val file = (check as? FileCheck.Present)?.path
    val unavailable = (failed || gone) && check == FileCheck.Missing
    LaunchedEffect(s.id, s.fileSha256.contentHashCode(), check, failed, gone) { if (check == FileCheck.Missing && !failed && !gone && s.fileSha256.isNotEmpty()) onDownload(s) }
    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.large).combinedClickable(role = Role.Button, onClickLabel = if (unavailable) stringResource(R.string.sticker_retry) else null, onClick = { if (unavailable) onDownload(s) else onSticker(s) }, onLongClickLabel = stringResource(R.string.sticker_details_title), onLongClick = { onDetails(s) }).padding(4.dp), contentAlignment = Alignment.Center) {
        val soundKey = panelSound?.takeIf { it.first == s.id }?.second ?: "panel:${s.id}"
        if (unavailable) Icon(Icons.Filled.Refresh, stringResource(R.string.sticker_retry), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else StickerImage(file, Modifier.fillMaxSize(), restartKey = rememberStickerRun(soundKey.takeIf { hasSound }))
        if (hasSound) StickerSoundBadge(soundKey, { onSound(s, false) }, Modifier.align(Alignment.BottomStart))
        if (s.isFavorite) Icon(Icons.Filled.Star, null, Modifier.align(Alignment.TopEnd).size(14.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

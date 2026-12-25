package com.whatsgo2.app.ui.home

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.topBarModeTransition
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialFast

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatTopBar(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    searchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    archivedHasUnread: Boolean = false,
    onArchiveClick: () -> Unit = {},
    onHomeSettings: () -> Unit = {},
    showArchive: Boolean = true,
    /** Adds "New chat" to the menu when given. */
    onNewChat: (() -> Unit)? = null,
    // selection mode: count > 0 swaps title row for action row. Search + tabs untouched.
    selectionCount: Int = 0,
    selectionAllPinned: Boolean = false,
    onSelectionClose: () -> Unit = {},
    onSelectionPin: () -> Unit = {},
    onSelectionArchive: () -> Unit = {},
    onSelectionDelete: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    // transparent when a home wallpaper is drawn behind the bar
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    // keep last non-zero count so the number doesn't flash "0" during exit animation
    var lastCount by remember { mutableIntStateOf(0) }
    if (selectionCount > 0) lastCount = selectionCount

    Surface(
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onBackground,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            AnimatedContent(
                targetState = selectionCount > 0,
                transitionSpec = { topBarModeTransition() },
                label = "topbar-mode",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) { selecting ->
                if (selecting) {
                    SelectionActionsRow(
                        count = lastCount,
                        showPin = true,
                        allPinned = selectionAllPinned,
                        archiveMode = false,
                        onClose = onSelectionClose,
                        onPin = onSelectionPin,
                        onArchive = onSelectionArchive,
                        onDelete = onSelectionDelete,
                        onSelectAll = onSelectAll
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (showArchive) IconButton(onClick = onArchiveClick) {
                            BadgedBox(badge = { if (archivedHasUnread) Badge() }) {
                                Icon(Icons.Filled.Archive, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_archived_chats))
                            }
                        }

                        Box {
                            IconButton(onClick = { onMenuExpandedChange(true) }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_more_options))
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { onMenuExpandedChange(false) },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isDark) stringResource(R.string.ui_switch_to_light_theme)
                                            else stringResource(R.string.ui_switch_to_dark_theme)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (isDark) Icons.Filled.LightMode
                                            else Icons.Filled.DarkMode,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        onToggleTheme()
                                        onMenuExpandedChange(false)
                                    }
                                )
                                if (onNewChat != null) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ui_new_chat)) },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = {
                                        onMenuExpandedChange(false)
                                        onNewChat()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ui_home_screen_settings)) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                    onClick = {
                                        onMenuExpandedChange(false)
                                        onHomeSettings()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val searchBarShape by animateDpAsState(
                targetValue = if (searchActive) 12.dp else 28.dp,
                animationSpec = spatialDefault(),
                label = "search-shape"
            )

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(com.whatsgo2.app.R.string.ui_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    AnimatedVisibility(
                        visible = query.isNotEmpty(),
                        enter = fadeIn(effectsDefault()) + scaleIn(spatialFast(), initialScale = 0.6f),
                        exit = fadeOut(effectsFast()) + scaleOut(effectsFast(), targetScale = 0.6f)
                    ) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(searchBarShape.coerceAtLeast(0.dp)),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor =
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedContainerColor =
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .onFocusChanged { onSearchActiveChange(it.isFocused) }
            )
        }
    }
}
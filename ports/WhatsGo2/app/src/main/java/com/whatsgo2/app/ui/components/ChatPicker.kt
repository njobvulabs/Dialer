package com.whatsgo2.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.call.ScallopShape
import com.whatsgo2.app.ui.theme.effectsDefault

/**
 * Searchable multi-select list of chats, used to forward messages and to add people to a call.
 * [eligible] filters the source list; at most [maxSelection] can be picked. [footer] receives the
 * current selection (e.g. to show a send button).
 */
@Composable
fun ColumnScope.ChatPicker(
    chats: List<ChatItem>,
    eligible: (ChatItem) -> Boolean,
    searchHint: String,
    emptyText: String,
    listMaxHeight: Dp,
    modifier: Modifier = Modifier,
    maxSelection: Int = Int.MAX_VALUE,
    footer: @Composable ColumnScope.(selected: List<ChatItem>) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val shown = remember(chats, query) {
        chats.filter { eligible(it) && it.name.contains(query.trim(), ignoreCase = true) }
    }
    Column(modifier) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text(searchHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true, shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = listMaxHeight),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(shown, key = { _, c -> c.id }) { i, chat ->
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) 24.dp else 6.dp, topEnd = if (i == 0) 24.dp else 6.dp,
                    bottomStart = if (i == shown.lastIndex) 24.dp else 6.dp,
                    bottomEnd = if (i == shown.lastIndex) 24.dp else 6.dp
                )
                val isSelected = chat.id in selected
                ChatPickerRow(chat, isSelected, shape) {
                    selected = when {
                        isSelected -> selected - chat.id
                        selected.size >= maxSelection -> selected
                        else -> selected + chat.id
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            Text(
                if (query.isBlank()) emptyText else stringResource(R.string.ui_no_matches),
                style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        val picked = remember(chats, selected) { selected.mapNotNull { id -> chats.firstOrNull { it.id == id } } }
        footer(picked)
    }
}

@Composable
private fun ChatPickerRow(chat: ChatItem, isSelected: Boolean, shape: RoundedCornerShape, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh, effectsDefault(), label = "picker-row-bg"
    )
    val content = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(container)
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // selected avatars become a scalloped "seat" with a check, M3E shape-on-selection
        if (isSelected) {
            Box(
                Modifier.size(44.dp).clip(ScallopShape(9, 0.08f)).background(scheme.primary),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary) }
        } else {
            Avatar(
                image = chat.avatarPath, size = 44.dp,
                fallback = AvatarFallback.Initial(chat.name),
                container = scheme.tertiaryContainer, content = scheme.onTertiaryContainer
            )
        }
        Text(
            chat.name, style = MaterialTheme.typography.titleMedium, color = content,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

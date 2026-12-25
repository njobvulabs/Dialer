package com.whatsgo2.app.ui.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.theme.GroupButton
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialFast

/** One button in a selection bar. [active] highlights a toggled state (e.g. pinned). */
data class SelectionAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val active: Boolean = false,
    val destructive: Boolean = false
)

/**
 * Close button, animated count and a connected group of actions. Shared by message selection in a
 * chat and chat selection on the home and archived lists.
 */
@Composable
fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    actions: List<SelectionAction>,
    modifier: Modifier = Modifier,
    countText: @Composable (Int) -> String = { it.toString() },
    countSize: TextUnit = 22.sp,
    /** Actions listed in a menu behind three dots, after the buttons. */
    overflow: List<SelectionAction> = emptyList()
) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel_selection), tint = cs.onSurface)
        }
        Box(Modifier.weight(1f).padding(start = 8.dp)) {
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(spatialFast()) { if (up) it else -it } + fadeIn(effectsDefault())) togetherWith
                        (slideOutVertically(effectsDefault()) { if (up) -it else it } + fadeOut(effectsFast()))
                },
                label = "selection-count"
            ) { n -> Text(countText(n), fontSize = countSize, fontWeight = FontWeight.Bold, color = cs.primary) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            actions.forEachIndexed { i, a ->
                GroupButton(
                    index = i, roundStart = i == 0, roundEnd = i == actions.lastIndex && overflow.isEmpty(),
                    container = when {
                        a.destructive -> cs.errorContainer
                        a.active -> cs.primaryContainer
                        else -> cs.secondaryContainer
                    },
                    content = when {
                        a.destructive -> cs.onErrorContainer
                        a.active -> cs.onPrimaryContainer
                        else -> cs.onSecondaryContainer
                    },
                    label = a.label,
                    onClick = a.onClick
                ) {
                    AnimatedContent(
                        targetState = a.icon,
                        transitionSpec = {
                            (scaleIn(spatialFast(), initialScale = 0.5f) + fadeIn(effectsDefault())) togetherWith
                                (scaleOut(effectsFast(), targetScale = 0.5f) + fadeOut(effectsFast()))
                        },
                        label = "selection-icon"
                    ) { icon -> Icon(icon, contentDescription = a.label) }
                }
            }
            if (overflow.isNotEmpty()) {
                var expanded by remember { mutableStateOf(false) }
                val more = stringResource(R.string.ui_more_options)
                Box {
                    GroupButton(
                        index = actions.size, roundStart = actions.isEmpty(), roundEnd = true,
                        container = cs.secondaryContainer, content = cs.onSecondaryContainer,
                        label = more, onClick = { expanded = true }
                    ) { Icon(Icons.Filled.MoreVert, contentDescription = more) }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        overflow.forEach { a ->
                            DropdownMenuItem(
                                text = { Text(a.label) },
                                leadingIcon = { Icon(a.icon, contentDescription = null) },
                                onClick = { expanded = false; a.onClick() }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
    }
}


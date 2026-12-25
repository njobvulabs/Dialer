package com.whatsgo2.app.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * M3E grouped list: rows sit 2dp apart (caller uses Arrangement.spacedBy(2.dp)),
 * big outer corners, small inner corners, and a pressed row rounds off.
 */
@Composable
private fun GroupedSurface(
    index: Int,
    count: Int,
    interaction: MutableInteractionSource,
    input: Modifier,
    modifier: Modifier,
    color: Color,
    pressMorph: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val pressed by interaction.collectIsPressedAsState()
    val morph = pressed && pressMorph
    val top by animateDpAsState(
        if (morph) Corner.Medium else if (index == 0) Corner.ExtraLarge else Corner.Tail,
        spatialFast(), label = "grouped-top"
    )
    val bottom by animateDpAsState(
        if (morph) Corner.Medium else if (index == count - 1) Corner.ExtraLarge else Corner.Tail,
        spatialFast(), label = "grouped-bottom"
    )
    val t = top.coerceAtLeast(0.dp)
    val b = bottom.coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(topStart = t, topEnd = t, bottomEnd = b, bottomStart = b)
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(color)
            .then(input)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
fun GroupedItem(
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    onClick: (() -> Unit)? = null,
    role: Role? = Role.Button,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val input = if (onClick != null) {
        Modifier.clickable(
            interactionSource = src, indication = LocalIndication.current,
            enabled = enabled, role = role, onClick = onClick
        )
    } else Modifier
    GroupedSurface(index, count, src, input, modifier, color, onClick != null && enabled, content)
}

@Composable
fun GroupedToggleItem(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val input = Modifier.toggleable(
        value = checked, interactionSource = src, indication = LocalIndication.current,
        enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange
    )
    GroupedSurface(index, count, src, input, modifier, color, enabled, content)
}

/** Hero / standalone card whose corners tighten while pressed. */
@Composable
fun MorphCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed && onClick != null) Corner.Large else Corner.ExtraLarge,
        spatialFast(), label = "morph-card"
    )
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val m = modifier.fillMaxWidth()
    if (onClick != null) {
        Surface(onClick = onClick, modifier = m, shape = shape, color = color, interactionSource = src) {
            Column(content = content)
        }
    } else {
        Surface(modifier = m, shape = shape, color = color) { Column(content = content) }
    }
}

@Composable
fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
    )
}
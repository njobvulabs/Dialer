package com.whatsgo2.app.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Top-bar mode swap (normal <-> selection): new content springs up and in, old shrinks away upward. */
fun AnimatedContentTransitionScope<Boolean>.topBarModeTransition(): ContentTransform =
    (fadeIn(effectsDefault()) +
            slideInVertically(spatialDefault()) { it / 2 } +
            scaleIn(spatialDefault(), initialScale = 0.9f))
        .togetherWith(
            fadeOut(effectsFast()) +
                    slideOutVertically(effectsDefault()) { -it / 2 } +
                    scaleOut(effectsDefault(), targetScale = 0.9f)
        )

/**
 * Connected button group segment (shared by home and chat selection bars).
 * Outer corners stay round, inner corners are tight. On press the inner corners round off
 * and the segment widens. Segments appear with a staggered spring.
 */
@Composable
fun GroupButton(
    index: Int,
    roundStart: Boolean,
    roundEnd: Boolean,
    container: Color,
    content: Color,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(45L * index); shown = true }
    val appear by animateFloatAsState(if (shown) 1f else 0f, spatialFast(), label = "gb-appear")

    val inner by animateDpAsState(if (pressed) 20.dp else Corner.Tight, spatialFast(), label = "gb-inner")
    val width by animateDpAsState(if (pressed) 62.dp else 52.dp, spatialFast(), label = "gb-width")
    val outer = Corner.Large
    val innerSafe = inner.coerceAtLeast(0.dp) // bouncy spring can undershoot below 0
    val shape = RoundedCornerShape(
        topStart = if (roundStart) outer else innerSafe,
        bottomStart = if (roundStart) outer else innerSafe,
        topEnd = if (roundEnd) outer else innerSafe,
        bottomEnd = if (roundEnd) outer else innerSafe
    )

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = appear; scaleY = appear
                alpha = appear.coerceIn(0f, 1f)
            }
            .size(width.coerceAtLeast(0.dp), 40.dp)
            .clip(shape)
            .background(container)
            .clickable(
                interactionSource = src,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides content) { icon() }
    }
}

data class ChoiceOption(val label: String, val icon: ImageVector? = null)

/**
 * Single-select connected button group (replaces RadioButton lists).
 * The selected segment morphs into a full pill; neighbours keep tight inner corners.
 */
@Composable
fun ConnectedChoiceRow(
    options: List<ChoiceOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, option ->
            val selected = i == selectedIndex
            val cs = MaterialTheme.colorScheme
            val full = 24.dp
            val outerStart = if (i == 0) full else Corner.Tight
            val outerEnd = if (i == options.lastIndex) full else Corner.Tight
            val cStart by animateDpAsState(if (selected) full else outerStart, spatialDefault(), label = "cc-start")
            val cEnd by animateDpAsState(if (selected) full else outerEnd, spatialDefault(), label = "cc-end")
            val bg by animateColorAsState(
                if (selected) cs.primary else cs.secondaryContainer, effectsDefault(), label = "cc-bg"
            )
            val fg by animateColorAsState(
                if (selected) cs.onPrimary else cs.onSecondaryContainer, effectsDefault(), label = "cc-fg"
            )
            val shape = RoundedCornerShape(
                topStart = cStart.coerceAtLeast(0.dp), bottomStart = cStart.coerceAtLeast(0.dp),
                topEnd = cEnd.coerceAtLeast(0.dp), bottomEnd = cEnd.coerceAtLeast(0.dp)
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(shape)
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    option.icon?.let {
                        Icon(it, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        option.label,
                        color = fg,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
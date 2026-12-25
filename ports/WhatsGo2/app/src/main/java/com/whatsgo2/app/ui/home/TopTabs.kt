package com.whatsgo2.app.ui.home

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.ui.theme.spatialFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.effectsDefault

import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ChatTopTabs(
    selected: TopTab,
    onSelect: (TopTab) -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    val haptic = LocalHapticFeedback.current
    val direction = LocalLayoutDirection.current

    BoxWithConstraints(Modifier.fillMaxWidth().background(containerColor).padding(vertical = 8.dp)) {
        val viewport = with(LocalDensity.current) { (maxWidth - EDGE * 2).roundToPx() }
        val scroll = rememberScrollState()
        // the tabs fill the row at any screen width, and scroll only when their words do not fit
        FilledRow(
            viewport = viewport,
            spacing = 8.dp,
            modifier = Modifier.horizontalScroll(scroll).padding(horizontal = EDGE).selectableGroup()
        ) {
            TopTab.entries.forEach { tab ->
                key(tab) {
                    val isSelected = tab == selected
                    val src = remember { MutableInteractionSource() }
                    val pressed by src.collectIsPressedAsState()
                    // Scrolls this row only. bringIntoView would also scroll the home pager around it,
                    // dragging the screen back to Chats as soon as this page was built beside Updates.
                    var span by remember { mutableStateOf<IntRange?>(null) }
                    LaunchedEffect(isSelected, viewport, span) {
                        val at = span ?: return@LaunchedEffect
                        if (!isSelected) return@LaunchedEffect
                        if (at.first < scroll.value) scroll.animateScrollTo(at.first)
                        else if (at.last > scroll.value + viewport) scroll.animateScrollTo(at.last - viewport)
                    }

                    val transition = updateTransition(targetState = isSelected, label = "tab")

                    // Expressive shape morph: selected = full pill, unselected = softer rounded rect
                    val corner by transition.animateDp(
                        transitionSpec = { spatialDefault() },
                        label = "corner"
                    ) { sel -> if (sel) 28.dp else 12.dp }

                    val backgroundColor by transition.animateColor(
                        transitionSpec = { effectsDefault() },
                        label = "bg"
                    ) { sel ->
                        if (sel) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    }

                    val contentColor by transition.animateColor(
                        transitionSpec = { effectsDefault() },
                        label = "content"
                    ) { sel ->
                        if (sel) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.94f else 1f,
                        animationSpec = spatialFast(),
                        label = "tab-press"
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .onPlaced { placed ->
                                // measured from the side the row starts on, as the scroll position is
                                val x = placed.positionInParent().x.roundToInt()
                                val row = placed.parentLayoutCoordinates?.size?.width ?: return@onPlaced
                                val start = if (direction == LayoutDirection.Rtl) row - x - placed.size.width else x
                                span = start..start + placed.size.width
                            }
                            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                            .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                            .drawBehind { drawRect(backgroundColor) }
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                interactionSource = src,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                onClick = {
                                    if (!isSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(tab)
                                }
                            )
                            .padding(horizontal = MIN_TAB_PADDING, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(tab.labelRes),
                            color = contentColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** From the screen edges, in line with the search bar above. */
private val EDGE = 16.dp
/** Beside a tab's word when space is short; spare width is added to this. */
private val MIN_TAB_PADDING = 8.dp

/** A row at least [viewport] pixels wide: spare width is shared equally between its children. */
@Composable
private fun FilledRow(viewport: Int, spacing: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { children, constraints ->
        val gap = spacing.roundToPx()
        val widths = filledWidths(
            children.map { it.maxIntrinsicWidth(constraints.maxHeight) },
            viewport - gap * (children.size - 1)
        )
        val placed = children.mapIndexed { i, child -> child.measure(Constraints.fixedWidth(widths[i])) }
        val height = placed.maxOfOrNull { it.height } ?: 0
        layout(widths.sum() + gap * (placed.size - 1).coerceAtLeast(0), height) {
            var x = 0
            placed.forEach {
                it.placeRelative(x, 0)
                x += it.width + gap
            }
        }
    }
}

/**
 * [natural] widths stretched to add up to [available] pixels, each by the same amount. They are
 * left as they are when they already need that much or more.
 */
internal fun filledWidths(natural: List<Int>, available: Int): List<Int> {
    val spare = available - natural.sum()
    if (spare <= 0 || natural.isEmpty()) return natural
    // the pixels that do not divide evenly go one each to the first ones
    return natural.mapIndexed { i, width -> width + spare / natural.size + if (i < spare % natural.size) 1 else 0 }
}

/**
 * How far the filter tabs have slid up out of view as the chat list scrolls under them: 0 while
 * shown, down to minus their height when hidden. Scrolling the list down hides them as the finger
 * moves; scrolling back up brings them straight back, before the list itself moves.
 */
@Stable
class TabsCollapseState {
    var offsetPx by mutableFloatStateOf(0f)
        private set
    internal var heightPx = 0f

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (heightPx <= 0f || available.y == 0f) return Offset.Zero
            val next = (offsetPx + available.y).coerceIn(-heightPx, 0f)
            val used = next - offsetPx
            offsetPx = next
            return Offset(0f, used)
        }
    }

    /** Shows the tabs again, for a list that starts from its top. */
    fun reset() { offsetPx = 0f }
}

/** Lays the tabs out as tall as they are left visible, sliding up and fading as they hide. */
fun Modifier.collapsingTabs(state: TabsCollapseState): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    state.heightPx = placeable.height.toFloat()
    val offset = state.offsetPx.roundToInt().coerceIn(-placeable.height, 0)
    val visible = placeable.height + offset
    val shown = if (placeable.height > 0) visible / placeable.height.toFloat() else 1f
    layout(placeable.width, visible) {
        placeable.placeRelativeWithLayer(0, offset) { alpha = shown }
    }
}.clipToBounds()

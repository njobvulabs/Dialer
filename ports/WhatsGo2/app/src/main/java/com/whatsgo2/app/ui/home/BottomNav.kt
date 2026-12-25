package com.whatsgo2.app.ui.home

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialDefault
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Width of one destination; the indicator slides across these. */
private val NavItemWidth = 74.dp
private val NavItemHeight = 48.dp

@Composable
fun FloatingBottomNav(
    selected: BottomDest,
    onSelect: (BottomDest) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    // one indicator for the whole bar: it springs to the chosen destination and stretches while it travels
    val position by animateFloatAsState(selected.ordinal.toFloat(), spatialDefault(), label = "nav-indicator")
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .shadow(10.dp, RoundedCornerShape(32.dp)),
        shape = RoundedCornerShape(32.dp),
        color = cs.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        Box(Modifier.padding(8.dp)) {
            val indicator = cs.primary
            Box(
                Modifier.matchParentSize().drawBehind {
                    val width = NavItemWidth.toPx()
                    val stretch = minOf(abs(selected.ordinal - position), 1f) * 18.dp.toPx()
                    drawRoundRect(
                        color = indicator,
                        topLeft = Offset(position * width - stretch / 2, 0f),
                        size = Size(width + stretch, size.height),
                        cornerRadius = CornerRadius(size.height / 2)
                    )
                }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BottomDest.entries.forEach { dest ->
                    val isSelected = dest == selected
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) cs.onPrimary else cs.onSurfaceVariant,
                        animationSpec = effectsDefault(), label = "pill-content"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.15f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "icon-scale"
                    )
                    Box(
                        modifier = Modifier
                            .size(NavItemWidth, NavItemHeight)
                            .clip(RoundedCornerShape(24.dp))
                            // selectable (not clickable) so TalkBack announces "Tab, selected"
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!isSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(dest)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // the outlined icon melts into the filled one
                        Crossfade(isSelected, animationSpec = effectsDefault(), label = "nav-icon") { on ->
                            Icon(
                                imageVector = if (on) dest.filledIcon else dest.icon,
                                contentDescription = stringResource(dest.labelRes),
                                tint = contentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                            )
                        }
                    }
                }
            }
        }
    }
}

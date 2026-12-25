package com.whatsgo2.app.ui.call

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.core.call.CallReactionUi
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast

val QuickReactions = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

/** Pill of emoji. Each chip tightens its corners and squashes slightly while pressed. */
@Composable
fun ReactionPicker(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) { QuickReactions.forEach { ReactionChip(it, onPick) } }
}

@Composable
private fun ReactionChip(emoji: String, onPick: (String) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 14.dp else 24.dp, spatialFast(), label = "react-corner")
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spatialFast(), label = "react-scale")
    val reactLabel = stringResource(R.string.ui_react_with_x, emoji)
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button) { onPick(emoji) }
            .semantics { contentDescription = reactLabel },
        contentAlignment = Alignment.Center
    ) { Text(emoji, fontSize = 24.sp) }
}

/** Reactions rise from the bottom centre, wobble sideways by id and fade out. */
@Composable
fun ReactionFloaters(reactions: List<CallReactionUi>, reducedMotion: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) { reactions.forEach { r -> key(r.id) { FloatingReaction(r, reducedMotion) } } }
}

@Composable
private fun BoxScope.FloatingReaction(r: CallReactionUi, reducedMotion: Boolean) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(2800, easing = LinearOutSlowInEasing)) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(if (shown) 1f else 0.3f, spatialDefault(), label = "react-pop")

    val p = progress.value
    val dx = ((r.id * 37 % 120) - 60).toInt()
    val dy = if (reducedMotion) 0f else p * 240f
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .offset(x = dx.dp, y = (-dy).dp)
            .graphicsLayer { alpha = (1f - p * p).coerceIn(0f, 1f); scaleX = pop; scaleY = pop },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(r.emoji, fontSize = 44.sp)
        Text(
            r.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 10.dp, vertical = 2.dp)
        )
    }
}
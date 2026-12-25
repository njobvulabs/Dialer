package com.whatsgo2.app.ui.theme

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * A full-size layer that sits on top of another screen and dismisses with the predictive back gesture.
 *
 * While the user drags: the layer shrinks, slides toward the swipe edge, rounds its corners,
 * gains a shadow and fades out near the end, so the screen underneath is revealed.
 * Release to commit: it finishes the exit and calls [onBack]. Release early: it springs back.
 * Without a gesture (back arrow, 3-button nav) it plays the same exit from progress 0.
 */
@Composable
fun PredictiveBackLayer(
    visible: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val enter = remember { Animatable(if (visible) 1f else 0f) }   // screen entrance, 0..1
    val back = remember { Animatable(0f) }                         // gesture progress, 0..1
    var edge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var composed by remember { mutableStateOf(visible) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            back.snapTo(0f)
            enter.animateTo(1f, spatialDefault())
        } else {
            enter.animateTo(0f, spatialNoBounce())
            composed = false
            back.snapTo(0f)
        }
    }

    PredictiveBackHandler(enabled = visible) { events ->
        try {
            events.collect { e ->
                edge = e.swipeEdge
                back.snapTo(e.progress)
            }
            // Gesture committed: finish the exit, then let the caller change state.
            back.animateTo(1f, spring(dampingRatio = 1f, stiffness = 900f))
            onBack()
        } catch (c: CancellationException) {
            // Gesture cancelled: spring back. Needs its own scope because this coroutine is cancelled.
            scope.launch { back.animateTo(0f, spatialDefault()) }
            throw c
        }
    }

    if (!composed) return

    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }   // keep touches off the screen underneath
            .graphicsLayer {
                val e = enter.value.coerceIn(0f, 1f)
                val p = back.value.coerceIn(0f, 1f)
                val dir = if (edge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                val scale = lerp(1f, 0.9f, p)
                scaleX = scale
                scaleY = scale
                translationX = (1f - e) * size.width * 0.12f + dir * p * 24.dp.toPx()
                alpha = e * (1f - p * p)
                shape = RoundedCornerShape(28.dp.toPx() * p)
                clip = true
                shadowElevation = 12.dp.toPx() * p
            }
            .background(bg)
    ) {
        content()
    }
}
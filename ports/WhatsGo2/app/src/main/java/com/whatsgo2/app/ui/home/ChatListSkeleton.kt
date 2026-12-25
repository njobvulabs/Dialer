package com.whatsgo2.app.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.call.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos

/** How wide each placeholder row's two lines are, so the rows don't look stamped out. */
private val LINE_WIDTHS = listOf(
    0.45f to 0.80f, 0.62f to 0.55f, 0.38f to 0.70f, 0.55f to 0.90f,
    0.48f to 0.50f, 0.68f to 0.75f, 0.40f to 0.62f, 0.58f to 0.84f
)
private const val ROWS = 10

/**
 * Stands in for the chat list while it is read from storage: rows in the real layout, with a
 * soft wave running down them.
 */
@Composable
internal fun ChatListSkeleton(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.home_loading_chats)
    val wave: State<Float> = if (rememberReducedMotion()) remember { mutableFloatStateOf(0f) }
    else rememberInfiniteTransition(label = "skeleton").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1_200, easing = LinearEasing)), label = "wave"
    )
    Column(
        modifier.fillMaxSize().clipToBounds().padding(top = 4.dp)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        repeat(ROWS) { row ->
            val (name, message) = LINE_WIDTHS[row % LINE_WIDTHS.size]
            Row(
                Modifier.fillMaxWidth()
                    // read while drawing, so the wave costs no recomposition
                    .graphicsLayer {
                        val phase = wave.value - row * 0.09f
                        alpha = 0.7f + 0.3f * cos(2 * PI * phase).toFloat()
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Block(Modifier.size(52.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Block(Modifier.fillMaxWidth(name).height(14.dp))
                    Block(Modifier.fillMaxWidth(message).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun Block(modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape))
}

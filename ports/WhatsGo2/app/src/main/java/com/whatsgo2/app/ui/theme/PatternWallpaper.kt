package com.whatsgo2.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize

/** The chat pattern wallpaper: doodles over a colour or gradient, filling whatever space it is given. */
@Composable
fun PatternWallpaper(pattern: ChatPattern, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val backdrop = remember(pattern.background, pattern.amoled, scheme.primaryContainer, scheme.tertiaryContainer) { pattern.backdrop(scheme) }
    val doodles = remember(pattern.tint, backdrop) { pattern.doodleColor(backdrop) }
    val brush = remember(backdrop) {
        if (backdrop.size == 1) Brush.linearGradient(listOf(backdrop[0], backdrop[0])) else Brush.linearGradient(backdrop)
    }
    val context = LocalContext.current
    BoxWithConstraints(modifier.fillMaxSize().background(brush)) {
        // the bitmap is made once per size, a little smaller than the screen on large ones
        val size = remember(constraints.maxWidth, constraints.maxHeight) {
            val longest = maxOf(constraints.maxWidth, constraints.maxHeight)
            val shrink = if (longest > MAX_SIDE) MAX_SIDE.toFloat() / longest else 1f
            IntSize((constraints.maxWidth * shrink).toInt().coerceAtLeast(1), (constraints.maxHeight * shrink).toInt().coerceAtLeast(1))
        }
        val mask by produceState<ImageBitmap?>(null, size) { value = PatternSvg.render(context, size.width, size.height) }
        mask?.let { image ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    image = image,
                    dstSize = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()),
                    alpha = pattern.strength.coerceIn(0f, 1f),
                    colorFilter = ColorFilter.tint(doodles, BlendMode.SrcIn)
                )
            }
        }
        // the same dimming image wallpapers have, over backdrop and doodles together
        if (pattern.dim > 0f) {
            // dimming a dark wallpaper darkens it; on a light one it softens it towards white instead
            val veil = if (backdrop.map { it.luminance() }.average() > 0.45) Color.White else Color.Black
            Box(Modifier.fillMaxSize().background(veil.copy(alpha = pattern.dim.coerceIn(0f, 1f))))
        }
    }
}

private const val MAX_SIDE = 2400

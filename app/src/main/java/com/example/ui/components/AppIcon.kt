package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.apps.AppArtwork
import com.example.ui.theme.AppCornerRadius

/** Launcher icon shape preference: Rounded (0), Circle (1), Square (2), Squircle (3). */
fun appIconShape(iconShape: Int): Shape = when (iconShape) {
    1 -> CircleShape
    2 -> RoundedCornerShape(0.dp)
    3 -> RoundedCornerShape(28.dp)
    else -> AppCornerRadius.md
}

/**
 * Full-colour app artwork used by the launcher and related surfaces.
 *
 * Installed/sandbox APKs pass their real [iconBitmap] and are drawn edge-to-edge.
 * Built-in entries resolve a curated brand wash + bundled logo (or their Material
 * glyph) through [AppArtwork], so nothing needs a network request to render.
 */
@Composable
fun AppIcon(
    icon: ImageVector,
    appId: String? = null,
    title: String = "",
    iconBitmap: ImageBitmap? = null,
    shape: Shape = AppCornerRadius.md,
    size: Dp = 56.dp,
    iconSize: Dp = size * 0.5f,
    modifier: Modifier = Modifier
) {
    val artwork = AppArtwork.forId(appId ?: "", title)
    val brush = Brush.linearGradient(artwork.colors)

    Box(
        modifier = modifier
            .size(size)
            .shadow(4.dp, shape, clip = false)
            .clip(shape)
            .background(brush)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (artwork.logoRes != null) {
            Image(
                painter = painterResource(artwork.logoRes),
                contentDescription = null,
                contentScale = if (artwork.fullBleedLogo) ContentScale.Crop else ContentScale.Fit,
                modifier = if (artwork.fullBleedLogo) Modifier.fillMaxSize() else Modifier.fillMaxSize(0.56f)
            )
        } else if (artwork.monogram != null) {
            Text(
                text = artwork.monogram,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.30f).sp,
                maxLines = 1
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

package com.whatsgo2.app.ui.theme

import com.whatsgo2.app.ui.components.rememberExistingPath

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import java.io.File

@Composable
fun WallpaperBackground(
    uri: String?,
    dim: Float,
    modifier: Modifier = Modifier
) {
    if (uri.isNullOrBlank()) return
    val file = rememberExistingPath(uri)?.let(::File) ?: return

    val alpha = dim.coerceIn(0f, 1f)
    val scrim = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(modifier.fillMaxSize()) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (alpha > 0f) {
            Box(Modifier.fillMaxSize().background(scrim.copy(alpha = alpha)))
        }
    }
}
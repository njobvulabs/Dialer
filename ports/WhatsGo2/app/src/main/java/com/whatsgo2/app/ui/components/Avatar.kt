package com.whatsgo2.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.whatsgo2.app.ui.theme.LocalAvatarStyle
import com.whatsgo2.app.ui.theme.shape
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.io.File

/** What an [Avatar] shows when there is no photo. */
sealed interface AvatarFallback {
    data object Person : AvatarFallback
    data object Group : AvatarFallback
    data class Initial(val name: String) : AvatarFallback
    data class Glyph(val icon: ImageVector) : AvatarFallback
}

/**
 * The one avatar used across chats, calls, pickers and status rows. [image] is a local path or a URL.
 * Coil loads off the main thread at the displayed pixel size; a missing file falls back silently, so
 * nothing touches the disk during composition.
 */
@Composable
fun Avatar(
    image: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    fallback: AvatarFallback = AvatarFallback.Person,
    shape: Shape = LocalAvatarStyle.current.shape(),
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    contentDescription: String? = null,
    initialSize: TextUnit = (size.value * 0.4f).sp
) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val request = remember(image, px) {
        image?.takeIf { it.isNotBlank() }?.let {
            val data: Any = if (it.startsWith("/")) File(it) else it
            ImageRequest.Builder(context).data(data).size(px, px).crossfade(false).build()
        }
    }
    Box(
        modifier.size(size).clip(shape).background(container),
        contentAlignment = Alignment.Center
    ) {
        when (fallback) {
            AvatarFallback.Person -> Icon(Icons.Filled.Person, null, Modifier.size(size * 0.58f), tint = content)
            AvatarFallback.Group -> Icon(Icons.Filled.Group, null, Modifier.size(size * 0.58f), tint = content)
            is AvatarFallback.Glyph -> Icon(fallback.icon, null, Modifier.size(size * 0.5f), tint = content)
            is AvatarFallback.Initial -> Text(
                fallback.name.trim().take(1).uppercase().ifEmpty { "?" },
                color = content, fontWeight = FontWeight.Bold, fontSize = initialSize
            )
        }
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

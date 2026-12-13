package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.util.ApkIconLoader
import com.example.util.SafDocument
import java.io.File

/**
 * Shows the real icon of a directly picked .apk, falling back to the generic
 * Android glyph (or a caller-supplied icon) while loading or on failure.
 */
@Composable
fun ApkFileIcon(
    fileName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    file: File? = null,
    document: SafDocument? = null,
    fallback: ImageVector = AppIcons.Android,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val context = LocalContext.current
    val isApk = ApkIconLoader.isDirectApk(fileName)
    var bitmap by remember(fileName, file?.path, file?.lastModified(), document?.uri) {
        mutableStateOf<ImageBitmap?>(null)
    }

    LaunchedEffect(fileName, file?.path, file?.lastModified(), document?.uri) {
        bitmap = if (!isApk) {
            null
        } else if (document != null) {
            ApkIconLoader.loadForDocumentAsync(context, document)
        } else if (file != null) {
            ApkIconLoader.loadForFileAsync(context, file)
        } else {
            null
        }
    }

    if (isApk && bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
    } else {
        Icon(fallback, contentDescription = null, tint = tint, modifier = modifier.size(size))
    }
}

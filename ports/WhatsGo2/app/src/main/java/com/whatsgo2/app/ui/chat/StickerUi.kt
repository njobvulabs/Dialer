package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.ui.components.rememberExistingPath

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File

private var stickerLoaderInstance: ImageLoader? = null
internal fun stickerLoader(context: Context): ImageLoader = stickerLoaderInstance ?: synchronized(ImageLoader::class.java) {
    stickerLoaderInstance ?: ImageLoader.Builder(context.applicationContext).components {
        if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
    }.build().also { stickerLoaderInstance = it }
}

/**
 * A number that changes each time the sound [soundId] starts playing. Passing it to [StickerImage]
 * as its restart key begins the animation together with the sound.
 */
@Composable
internal fun rememberStickerRun(soundId: String?): Int {
    if (soundId == null) return 0
    val playback = LocalVoicePlayer.current.state.collectAsStateWithLifecycle()
    var run by remember(soundId) { mutableIntStateOf(0) }
    LaunchedEffect(soundId) {
        snapshotFlow { playback.value.takeIf { it.messageId == soundId && it.playing }?.run }
            .collect { if (it != null) run = it }
    }
    return run
}

/** A sticker picture; its animation starts over whenever [restartKey] changes. */
@Composable
fun StickerImage(path: String?, modifier: Modifier = Modifier, restartKey: Int = 0) {
    val context = LocalContext.current
    val file = rememberExistingPath(path)?.let(::File)
    if (file == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
        return
    }
    // the last picture shown stays until its replacement is ready, so restarting doesn't blink
    var shown by remember(file) { mutableIntStateOf(restartKey) }
    Box(modifier) {
        for (run in listOf(shown, restartKey).distinct()) {
            key(run) {
                val request = remember(file) {
                    ImageRequest.Builder(context).data(file).apply {
                        // a cached animation would carry on from where it was
                        if (run != 0) memoryCachePolicy(CachePolicy.DISABLED)
                    }.build()
                }
                coil3.compose.AsyncImage(
                    request, contentDescription = null, imageLoader = stickerLoader(context),
                    modifier = Modifier.matchParentSize().alpha(if (run == shown) 1f else 0f),
                    contentScale = ContentScale.Fit,
                    onSuccess = { if (run == restartKey) shown = run }
                )
            }
        }
    }
}

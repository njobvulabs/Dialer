package com.whatsgo2.app.ui.call

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.core.call.CallUiState
import com.whatsgo2.app.core.call.CallVideoBridge
import kotlin.math.max
import kotlin.math.min

private fun Context.lifecycleOwner(): LifecycleOwner? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is LifecycleOwner) return c; c = c.baseContext }
    return null
}

/**
 * Keeps the camera running for the whole call, also while the call UI is minimized.
 * Composed once in [CallOverlay]; it owns no pixels.
 */
@Composable
fun CameraHost(active: Boolean, front: Boolean) {
    val ctx = LocalContext.current
    val owner = remember(ctx) { ctx.lifecycleOwner() } ?: return
    val preview by CallVideoBridge.previewProvider.collectAsStateWithLifecycle()

    LaunchedEffect(active, front, preview, owner) {
        if (active) CallVideoBridge.bind(ctx, owner, front, preview) else CallVideoBridge.stopCapture()
    }
    // backgrounded app = no camera: tell the peer rather than freezing the picture
    DisposableEffect(owner, active) {
        val obs = LifecycleEventObserver { _, e ->
            if (!active) return@LifecycleEventObserver
            if (e == Lifecycle.Event.ON_STOP) CallManager.setCameraSuspended(true)
            if (e == Lifecycle.Event.ON_START) CallManager.setCameraSuspended(false)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    DisposableEffect(Unit) { onDispose { CallVideoBridge.stopCapture() } }
}

/** Small self-view with a flip button. */
@Composable
fun LocalPreview(onFlip: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHighest)) {
        AndroidView(
            factory = { c ->
                PreviewView(c).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    CallVideoBridge.previewProvider.value = surfaceProvider
                }
            },
            onRelease = { CallVideoBridge.previewProvider.value = null },
            modifier = Modifier.fillMaxSize()
        )
        IconButton(
            onClick = onFlip,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
        ) { Icon(Icons.Filled.FlipCameraAndroid, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_switch_camera), tint = Color.White, modifier = Modifier.size(20.dp)) }
    }
}

private class VideoTextureView(ctx: Context) : TextureView(ctx) {
    var rot = 0
    var vw = 0
    var vh = 0
    var fill = false

    fun applyTransform() {
        val w = width.toFloat(); val h = height.toFloat()
        if (w == 0f || h == 0f || vw == 0 || vh == 0) { setTransform(null); return }
        val m = Matrix()
        val cx = w / 2f; val cy = h / 2f
        m.postScale(vw / w, vh / h, cx, cy)                 // undo the default stretch -> natural aspect
        m.postRotate(rot * 90f, cx, cy)                     // peer orientation, quarter turns clockwise
        val rw = if (rot % 2 == 1) vh.toFloat() else vw.toFloat()
        val rh = if (rot % 2 == 1) vw.toFloat() else vh.toFloat()
        val s = if (fill) max(w / rw, h / rh) else min(w / rw, h / rh)
        m.postScale(s, s, cx, cy)
        setTransform(m)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        applyTransform()
    }
}

/** One decoded remote video. [key] is "" for 1:1 calls, the participant's JID in a group call. */
@Composable
fun RemoteVideo(key: String, modifier: Modifier = Modifier, fill: Boolean = false) {
    val remote by CallVideoBridge.remoteState.collectAsStateWithLifecycle()
    val rot = remote.orientations[key] ?: 0
    val size = remote.sizes[key]
    AndroidView(
        factory = { c ->
            VideoTextureView(c).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) =
                        CallVideoBridge.attachSurface(key, Surface(st))
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        CallVideoBridge.detachSurface(key); return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        update = { v -> v.rot = rot; v.vw = size?.first ?: 0; v.vh = size?.second ?: 0; v.fill = fill; v.applyTransform() },
        onRelease = { CallVideoBridge.detachSurface(key) },
        modifier = modifier
    )
}

/** Full-screen remote video: one picture for 1:1, a tile grid for group calls. */
@Composable
fun VideoStage(state: CallUiState, modifier: Modifier = Modifier) {
    val remote by CallVideoBridge.remoteState.collectAsStateWithLifecycle()
    val keys = remote.remoteKeys
    val tiles = if (state.isGroup) keys.filter { it.isNotEmpty() } else listOf("")
    if (tiles.size <= 1) {
        RemoteVideo(tiles.firstOrNull() ?: "", modifier.fillMaxSize(), fill = true)
        return
    }
    Column(modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val name = state.participants.firstOrNull {
                        it.jid.substringBefore(':').substringBefore('@') == key.substringBefore(':').substringBefore('@')
                    }?.name ?: stringResource(R.string.ui_participant)
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Color.Black)) {
                        RemoteVideo(key, Modifier.fillMaxSize(), fill = true)
                        Text(
                            name,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

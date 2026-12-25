package com.whatsgo2.app.ui.theme

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberCoroutineScope

private const val MIN_USER_SCALE = 1f
private const val MAX_USER_SCALE = 5f
private const val MAX_OUTPUT_PX = 1440

@Composable
fun WallpaperCropDialog(
    sourceFile: File,
    /** File name prefix of the wallpaper being replaced; other wallpapers are kept. */
    namePrefix: String,
    onConfirm: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }

    var userScale by remember { mutableFloatStateOf(1f) }
    var userOffset by remember { mutableStateOf(Offset.Zero) }
    val animScale = remember { Animatable(1f) }
    val animOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }

    fun clampOffset(offset: Offset, scale: Float, view: IntSize): Offset {
        if (view.width <= 0 || view.height <= 0) return Offset.Zero
        val maxX = view.width * (scale - 1f) / 2f
        val maxY = view.height * (scale - 1f) / 2f
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    fun snapTo(newScale: Float, newOffset: Offset) {
        userScale = newScale
        userOffset = newOffset
        scope.launch {
            animScale.snapTo(newScale)
            animOffset.snapTo(newOffset)
        }
    }

    fun animateTo(newScale: Float, newOffset: Offset) {
        userScale = newScale
        userOffset = newOffset
        scope.launch {
            launch { animScale.animateTo(newScale, spring(0.8f, 380f)) }
            launch { animOffset.animateTo(newOffset, spring(0.8f, 380f)) }
        }
    }

    // Clean up the temp file if the dialog is dismissed without confirming.
    DisposableEffect(sourceFile) {
        onDispose { runCatching { sourceFile.delete() } }
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { viewport = it }
        ) {
            AsyncImage(
                model = sourceFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(viewport) {
                        detectTapGestures(
                            onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val targetScale = if (userScale > 1.01f) 1f else 2f
                                val targetOffset = if (targetScale == 1f) Offset.Zero
                                else clampOffset(userOffset, targetScale, viewport)
                                animateTo(targetScale, targetOffset)
                            }
                        )
                    }
                    .pointerInput(viewport) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (userScale * zoom).coerceIn(MIN_USER_SCALE, MAX_USER_SCALE)
                            snapTo(newScale, clampOffset(userOffset + pan, newScale, viewport))
                        }
                    }
                    .graphicsLayer {
                        scaleX = animScale.value
                        scaleY = animScale.value
                        translationX = animOffset.value.x
                        translationY = animOffset.value.y
                    }
            )

            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (!saving) onDismiss() }, enabled = !saving) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel), tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.ui_set_wallpaper), color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            if (saving) return@IconButton
                            saving = true
                            val finalScale = userScale
                            val finalOffset = userOffset
                            scope.launch {
                                val file = cropWallpaper(context, sourceFile, namePrefix, viewport, finalScale, finalOffset)
                                saving = false
                                if (file != null) onConfirm(file)
                                else {
                                    Log.e("WallpaperCrop", "cropWallpaper returned null — see above")
                                    onDismiss()
                                }
                            }
                        },
                        enabled = !saving
                    ) {
                        if (saving) CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        ) else Icon(Icons.Filled.Check, stringResource(R.string.ui_set_as_wallpaper), tint = Color.White)
                    }
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.ui_pinch_to_zoom_drag_to_pan),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.weight(1f))
                    if (userScale > 1.01f || userOffset != Offset.Zero) {
                        AssistChip(
                            onClick = { animateTo(1f, Offset.Zero) },
                            label = { Text(stringResource(R.string.ui_reset), color = Color.White) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = Color.White.copy(alpha = 0.18f),
                                labelColor = Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private suspend fun cropWallpaper(
    context: android.content.Context,
    sourceFile: File,
    namePrefix: String,
    viewport: IntSize,
    userScale: Float,
    userOffset: Offset
): File? = withContext(Dispatchers.IO) {
    runCatching {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            Log.e("WallpaperCrop", "source file missing or empty: ${sourceFile.absolutePath}")
            return@runCatching null
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        FileInputStream(sourceFile).use { BitmapFactory.decodeStream(it, null, bounds) }
        val oW = bounds.outWidth
        val oH = bounds.outHeight
        if (oW <= 0 || oH <= 0 || viewport.width <= 0 || viewport.height <= 0) {
            Log.e("WallpaperCrop", "invalid dims oW=$oW oH=$oH vW=${viewport.width} vH=${viewport.height}")
            return@runCatching null
        }

        val vW = viewport.width.toFloat()
        val vH = viewport.height.toFloat()
        val totalScale = max(vW / oW, vH / oH) * userScale
        val originX = (vW - oW * totalScale) / 2f + userOffset.x
        val originY = (vH - oH * totalScale) / 2f + userOffset.y

        val srcLeft   = (-originX / totalScale).roundToInt().coerceIn(0, oW - 1)
        val srcTop    = (-originY / totalScale).roundToInt().coerceIn(0, oH - 1)
        val srcRight  = ((vW - originX) / totalScale).roundToInt().coerceIn(srcLeft + 1, oW)
        val srcBottom = ((vH - originY) / totalScale).roundToInt().coerceIn(srcTop + 1, oH)
        val srcRect = Rect(srcLeft, srcTop, srcRight, srcBottom)

        var sample = 1
        while (srcRect.width() / sample > MAX_OUTPUT_PX ||
            srcRect.height() / sample > MAX_OUTPUT_PX) sample *= 2

        var region: Bitmap? = null
        val decoder = runCatching {
            FileInputStream(sourceFile).use { BitmapRegionDecoder.newInstance(it, false) }
        }.onFailure { Log.e("WallpaperCrop", "region decoder open failed", it) }.getOrNull()

        if (decoder != null) {
            region = runCatching {
                decoder.decodeRegion(srcRect, BitmapFactory.Options().apply { inSampleSize = sample })
            }.onFailure { Log.e("WallpaperCrop", "decodeRegion failed", it) }.getOrNull()
            decoder.recycle()
        }

        if (region == null) {
            Log.i("WallpaperCrop", "falling back to full decode")
            val fullOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val full = FileInputStream(sourceFile).use { BitmapFactory.decodeStream(it, null, fullOpts) }
            if (full == null) {
                Log.e("WallpaperCrop", "full decode failed")
                return@runCatching null
            }
            val bx = (srcRect.left / sample.toFloat()).roundToInt().coerceIn(0, full.width - 1)
            val by = (srcRect.top / sample.toFloat()).roundToInt().coerceIn(0, full.height - 1)
            val bw = (srcRect.width() / sample.toFloat()).roundToInt()
                .coerceIn(1, full.width - bx)
            val bh = (srcRect.height() / sample.toFloat()).roundToInt()
                .coerceIn(1, full.height - by)
            region = Bitmap.createBitmap(full, bx, by, bw, bh)
            if (region !== full) full.recycle()
        }

        if (region == null) return@runCatching null

        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val dest = File(dir, "$namePrefix${System.currentTimeMillis()}.jpg")
        dest.outputStream().use { out ->
            if (!region.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                Log.e("WallpaperCrop", "compress returned false")
                region.recycle(); dest.delete(); return@runCatching null
            }
        }
        region.recycle()
        dir.listFiles()?.filter { it != dest && it.name.startsWith(namePrefix) }?.forEach { it.delete() }
        Log.i("WallpaperCrop", "wrote ${dest.absolutePath} (${dest.length()} bytes)")
        dest
    }.onFailure { Log.e("WallpaperCrop", "crop failed", it) }.getOrNull()
}
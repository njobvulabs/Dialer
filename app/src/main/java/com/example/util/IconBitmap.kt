package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Rasterises an app icon into a bounded ImageBitmap so large APK assets are not retained. */
fun Drawable.toIconBitmap(maxPx: Int = 96): ImageBitmap? = runCatching {
    val source = if (this is BitmapDrawable) bitmap else null
    val srcWidth = source?.width?.takeIf { it > 0 } ?: intrinsicWidth.takeIf { it > 0 } ?: maxPx
    val srcHeight = source?.height?.takeIf { it > 0 } ?: intrinsicHeight.takeIf { it > 0 } ?: maxPx
    val scale = minOf(1f, maxPx.toFloat() / maxOf(srcWidth, srcHeight).toFloat())
    val width = (srcWidth * scale).toInt().coerceAtLeast(1)
    val height = (srcHeight * scale).toInt().coerceAtLeast(1)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    setBounds(0, 0, width, height)
    draw(canvas)
    out.asImageBitmap()
}.getOrNull()

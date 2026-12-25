package com.whatsgo2.app.ui.components

import kotlin.math.min
import kotlin.math.roundToInt

/** A square piece of a picture, in the picture's own pixels. */
data class CropSquare(val left: Int, val top: Int, val size: Int)

/**
 * The geometry of cropping a [width]×[height] picture in a square frame [frame] pixels wide.
 * At zoom 1 the shorter side fills the frame; pan moves the picture and is measured in frame pixels.
 */
class CropGeometry(private val width: Int, private val height: Int, private val frame: Float) {
    fun scale(zoom: Float): Float = frame / min(width, height) * zoom

    /** The furthest the picture can be moved from centre without leaving a gap in the frame. */
    fun maxPan(zoom: Float): Pair<Float, Float> {
        val s = scale(zoom)
        return ((width * s - frame) / 2f).coerceAtLeast(0f) to ((height * s - frame) / 2f).coerceAtLeast(0f)
    }

    fun square(zoom: Float, panX: Float, panY: Float): CropSquare {
        val s = scale(zoom)
        val size = (frame / s).roundToInt().coerceIn(1, min(width, height))
        val left = (((width * s - frame) / 2f - panX) / s).roundToInt().coerceIn(0, width - size)
        val top = (((height * s - frame) / 2f - panY) / s).roundToInt().coerceIn(0, height - size)
        return CropSquare(left, top, size)
    }
}

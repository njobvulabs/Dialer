package com.whatsgo2.app.data.media

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A zoom step the camera offers: [zoomRatio] on the camera [cameraId], shown to the user as
 * [factor] times the main lens.
 */
internal data class ZoomPreset(val cameraId: String, val zoomRatio: Float, val factor: Float)

/** A second camera facing the same way as the main one, [factor] times its magnification. */
internal data class ExtraLens(val cameraId: String, val factor: Float)

/**
 * The zoom steps for one side of the phone, widest first.
 *
 * Phones expose their lenses in two ways. Most join them into the main camera, whose zoom then
 * starts below 1× and changes lens by itself. Others list each lens as a camera of its own.
 */
internal fun zoomPresets(mainId: String, minZoom: Float, maxZoom: Float, extras: List<ExtraLens>): List<ZoomPreset> {
    val presets = mutableListOf<ZoomPreset>()
    val joinsWide = minZoom < 0.95f
    if (joinsWide) presets += ZoomPreset(mainId, minZoom, minZoom)
    presets += ZoomPreset(mainId, 1f, 1f)
    for (step in listOf(2f, 5f)) if (maxZoom >= step) presets += ZoomPreset(mainId, step, step)
    for (lens in extras.sortedBy { it.factor }) {
        // close to 1× is another view of the main lens, and a joined wide lens is already offered
        if (lens.factor in 0.85f..1.2f || (lens.factor < 1f && joinsWide)) continue
        if (presets.any { it.cameraId != mainId && sameStep(it.factor, lens.factor) }) continue
        // a real lens looks better than cropping the main one to about the same size
        presets.removeAll { it.factor != 1f && sameStep(it.factor, lens.factor) }
        presets += ZoomPreset(lens.cameraId, 1f, lens.factor)
    }
    return presets.sortedBy { it.factor }
}

private fun sameStep(a: Float, b: Float) = abs(a - b) <= 0.15f * maxOf(a, b)

/** What the zoom of the camera [cameraId] is multiplied by to give times the main lens. */
internal fun lensFactor(presets: List<ZoomPreset>, cameraId: String): Float =
    presets.firstOrNull { it.cameraId == cameraId }?.let { it.factor / it.zoomRatio } ?: 1f

/**
 * [zoom] after a swipe of [doublings]: positive zooms in. Each doubling takes the same distance, so
 * the picture grows at an even pace over the whole range.
 */
internal fun swipedZoom(zoom: Float, doublings: Float, minZoom: Float, maxZoom: Float): Float =
    (zoom * 2f.pow(doublings)).coerceIn(minZoom, maxZoom)

/** "0.5", "1", "2.4": one decimal, dropped when it is zero. */
internal fun zoomText(factor: Float): String {
    val tenths = (factor * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10f}"
}

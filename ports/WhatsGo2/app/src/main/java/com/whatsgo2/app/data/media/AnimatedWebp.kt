package com.whatsgo2.app.data.media

import java.io.ByteArrayOutputStream

/**
 * Reads an animated WebP apart so that its frames can be decoded one at a time, which Android's own
 * decoders don't offer. Container layout: https://developers.google.com/speed/webp/docs/riff_container
 */

/** One frame: where it goes on the canvas, how long it shows, and its picture as a still WebP. */
internal class WebpFrame(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    /** Draw over what is already there, rather than replacing that area. */
    val blend: Boolean,
    /** Clear this frame's area before the next one is drawn. */
    val dispose: Boolean,
    private val data: ByteArray,
    private val imageStart: Int,
    private val imageEnd: Int,
    private val alpha: Boolean
) {
    /** The frame as a complete still WebP file. */
    fun still(): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray(Charsets.US_ASCII))
        // a separate alpha chunk is only allowed in the extended format
        if (alpha) {
            body.write("VP8X".toByteArray(Charsets.US_ASCII))
            body.writeLittle(10, 4)
            body.writeLittle(0x10, 4)
            body.writeLittle(width - 1, 3)
            body.writeLittle(height - 1, 3)
        }
        body.write(data, imageStart, imageEnd - imageStart)
        val out = ByteArrayOutputStream(body.size() + 8)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.writeLittle(body.size(), 4)
        body.writeTo(out)
        return out.toByteArray()
    }
}

internal class WebpAnimation(val width: Int, val height: Int, val frames: List<WebpFrame>) {
    val durationMs: Long = frames.sumOf { it.durationMs }

    /** Which frame is on screen [timeMs] after the start. */
    fun frameAt(timeMs: Long): Int {
        var end = 0L
        for ((index, frame) in frames.withIndex()) {
            end += frame.durationMs
            if (timeMs < end) return index
        }
        return frames.lastIndex
    }
}

/** Browsers show frames this short or shorter for a tenth of a second, and so does this. */
private const val UNTIMED_FRAME_MS = 10L
private const val DEFAULT_FRAME_MS = 100L
private const val MAX_CANVAS = 4096
private const val MAX_FRAMES = 1_000

private fun ByteArrayOutputStream.writeLittle(value: Int, bytes: Int) {
    for (index in 0 until bytes) write(value ushr (8 * index) and 0xff)
}

private fun ByteArray.little(at: Int, bytes: Int): Long {
    var value = 0L
    for (index in 0 until bytes) value = value or ((this[at + index].toLong() and 0xff) shl (8 * index))
    return value
}

private fun ByteArray.tag(at: Int) = String(this, at, 4, Charsets.US_ASCII)

/** The frames of an animated WebP, or null if [data] isn't a well-formed one. */
internal fun parseAnimatedWebp(data: ByteArray): WebpAnimation? {
    if (data.size < 12 || data.tag(0) != "RIFF" || data.tag(8) != "WEBP") return null
    val end = minOf(data.little(4, 4) + 8, data.size.toLong()).toInt()
    var width = 0
    var height = 0
    val frames = ArrayList<WebpFrame>()
    var offset = 12
    while (offset + 8 <= end) {
        val size = data.little(offset + 4, 4)
        if (size > end - offset - 8) return null
        val body = offset + 8
        val length = size.toInt()
        when (data.tag(offset)) {
            "VP8X" -> {
                if (length < 10) return null
                width = data.little(body + 4, 3).toInt() + 1
                height = data.little(body + 7, 3).toInt() + 1
            }
            "ANMF" -> {
                if (length < 24 || frames.size >= MAX_FRAMES) return null
                var inner = body + 16
                var start = -1
                var stop = -1
                var alpha = false
                var pictures = 0
                while (inner + 8 <= body + length) {
                    val innerSize = data.little(inner + 4, 4)
                    if (innerSize > body + length - inner - 8) return null
                    val tag = data.tag(inner)
                    val next = inner + 8 + innerSize.toInt() + (innerSize.toInt() and 1)
                    if (tag == "ALPH" || tag == "VP8 " || tag == "VP8L") {
                        if (start < 0) start = inner
                        stop = minOf(next, body + length)
                        if (tag == "ALPH") alpha = true else pictures++
                    }
                    inner = next
                }
                if (pictures != 1) return null
                val duration = data.little(body + 12, 3)
                val flags = data[body + 15].toInt()
                frames += WebpFrame(
                    x = data.little(body, 3).toInt() * 2,
                    y = data.little(body + 3, 3).toInt() * 2,
                    width = data.little(body + 6, 3).toInt() + 1,
                    height = data.little(body + 9, 3).toInt() + 1,
                    durationMs = if (duration <= UNTIMED_FRAME_MS) DEFAULT_FRAME_MS else duration,
                    blend = flags and 0x02 == 0,
                    dispose = flags and 0x01 != 0,
                    data = data, imageStart = start, imageEnd = stop, alpha = alpha
                )
            }
        }
        offset = body + length + (length and 1)
    }
    if (width !in 1..MAX_CANVAS || height !in 1..MAX_CANVAS || frames.isEmpty()) return null
    if (frames.any { it.x + it.width > width || it.y + it.height > height }) return null
    return WebpAnimation(width, height, frames)
}

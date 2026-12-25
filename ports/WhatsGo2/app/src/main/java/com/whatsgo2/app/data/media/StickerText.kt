package com.whatsgo2.app.data.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import com.whatsgo2.app.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/** The fonts offered for sticker text. Those without a file are the phone's own. */
internal enum class StickerFont(@StringRes val label: Int, @FontRes val file: Int, private val family: String = "") {
    ANTON(R.string.sticker_font_meme, R.font.sticker_anton),
    BANGERS(R.string.sticker_font_comic_action, R.font.sticker_bangers),
    LUCKIEST(R.string.sticker_font_cartoon, R.font.sticker_luckiest_guy),
    COMIC(R.string.sticker_font_comic, R.font.sticker_comic_neue),
    MARKER(R.string.sticker_font_marker, R.font.sticker_permanent_marker),
    SCRIPT(R.string.sticker_font_script, R.font.sticker_pacifico),
    HORROR(R.string.sticker_font_horror, R.font.sticker_creepster),
    PIXEL(R.string.sticker_font_pixel, R.font.sticker_press_start),
    BOLD(R.string.attachment_font_bold, 0, "sans-serif"),
    SERIF(R.string.attachment_font_classic, 0, "serif");

    fun typeface(context: Context): Typeface = loaded.getOrPut(this) {
        val own = if (file == 0) null else runCatching { ResourcesCompat.getFont(context, file) }.getOrNull()
        own ?: Typeface.create(family.ifEmpty { "sans-serif" }, Typeface.BOLD)
    }

    private companion object {
        val loaded = ConcurrentHashMap<StickerFont, Typeface>()
    }
}

/**
 * One piece of text on a sticker. [x] and [y] place its centre and [size] its letters, all as
 * fractions of the sticker's side. [outlineWidth] is a fraction of the letter size.
 * A [outline] or [background] of 0 (fully transparent) means none.
 */
internal data class StickerText(
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.13f,
    val rotation: Float = 0f,
    val font: StickerFont = StickerFont.ANTON,
    val color: Int = -1,
    val outline: Int = 0xff000000.toInt(),
    val outlineWidth: Float = 0.14f,
    val background: Int = 0,
    val capitals: Boolean = false,
    val shadow: Boolean = false
) {
    val shown: String get() = if (capitals) text.uppercase() else text
}

/** The widest a line may be before it wraps, as a fraction of the sticker's side. */
private const val TEXT_ROOM = 0.96f

/** A text laid out for a sticker of a given side: its lines and the half size of its box. */
internal class StickerTextShape(
    val layout: StaticLayout,
    val paint: TextPaint,
    val halfWidth: Float,
    val halfHeight: Float
)

internal fun shapeStickerText(context: Context, mark: StickerText, side: Float): StickerTextShape {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    paint.typeface = mark.font.typeface(context)
    paint.textSize = (mark.size * side).coerceAtLeast(1f)
    val room = side * TEXT_ROOM
    val widest = mark.shown.split('\n').maxOf { paint.measureText(it) }
    val width = ceil(minOf(widest, room)).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(mark.shown, 0, mark.shown.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setIncludePad(false)
        .build()
    val padding = paint.textSize * 0.18f
    return StickerTextShape(layout, paint, width / 2f + padding, layout.height / 2f + padding)
}

/** Draws every text onto a square canvas of the given side. */
internal fun drawStickerTexts(context: Context, canvas: Canvas, texts: List<StickerText>, side: Float) {
    for (mark in texts) {
        if (mark.text.isBlank()) continue
        val shape = shapeStickerText(context, mark, side)
        val paint = shape.paint
        canvas.save()
        canvas.translate(mark.x * side, mark.y * side)
        canvas.rotate(mark.rotation)
        if (mark.background != 0) {
            val box = RectF(-shape.halfWidth, -shape.halfHeight, shape.halfWidth, shape.halfHeight)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mark.background }
            val corner = paint.textSize * 0.25f
            canvas.drawRoundRect(box, corner, corner, fill)
        }
        canvas.translate(-shape.layout.width / 2f, -shape.layout.height / 2f)
        val shadow = paint.textSize * 0.08f
        val outlined = mark.outline != 0 && mark.outlineWidth > 0f
        if (outlined) {
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            // half of a stroke hides under the letters
            paint.strokeWidth = paint.textSize * mark.outlineWidth
            paint.color = mark.outline
            if (mark.shadow) paint.setShadowLayer(shadow, shadow / 2, shadow / 2, 0xb0000000.toInt())
            shape.layout.draw(canvas)
            paint.clearShadowLayer()
        }
        paint.style = Paint.Style.FILL
        paint.color = mark.color
        if (mark.shadow && !outlined) paint.setShadowLayer(shadow, shadow / 2, shadow / 2, 0xb0000000.toInt())
        shape.layout.draw(canvas)
        canvas.restore()
    }
}

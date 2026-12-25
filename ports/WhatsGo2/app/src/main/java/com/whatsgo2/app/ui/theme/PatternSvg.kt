package com.whatsgo2.app.ui.theme

import android.content.Context
import android.util.Xml
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import kotlin.math.max

/**
 * Draws the bundled doodle SVG (assets/wallpapers/chat_pattern.svg) as black shapes on a transparent
 * bitmap the size of the screen, to be tinted when it is shown. It is a file of 745 plain
 * filled shapes, so only the path data is read; nothing else in the file is used.
 */
internal object PatternSvg {
    private const val ASSET = "wallpapers/chat_pattern.svg"
    private const val FALLBACK_WIDTH = 1440f
    private const val FALLBACK_HEIGHT = 2960f

    private class Shapes(val paths: List<Path>, val width: Float, val height: Float)

    private var shapes: Shapes? = null
    private var cached: Triple<Int, Int, ImageBitmap>? = null

    suspend fun render(context: Context, width: Int, height: Int): ImageBitmap = withContext(Dispatchers.Default) {
        synchronized(this@PatternSvg) { cached?.takeIf { it.first == width && it.second == height }?.third }
            ?: draw(load(context.applicationContext), width, height).also {
                synchronized(this@PatternSvg) { cached = Triple(width, height, it) }
            }
    }

    @Synchronized
    private fun load(context: Context): Shapes = shapes ?: parse(context).also { shapes = it }

    private fun parse(context: Context): Shapes {
        val paths = ArrayList<Path>(800)
        var width = FALLBACK_WIDTH
        var height = FALLBACK_HEIGHT
        context.assets.open(ASSET).use { input ->
            val xml = Xml.newPullParser()
            xml.setInput(input, null)
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.name) {
                    "svg" -> xml.getAttributeValue(null, "viewBox")?.trim()?.split(Regex("[ ,]+"))
                        ?.takeIf { it.size == 4 }?.let { box ->
                            box[2].toFloatOrNull()?.let { width = it }
                            box[3].toFloatOrNull()?.let { height = it }
                        }
                    "path" -> xml.getAttributeValue(null, "d")?.let { d ->
                        runCatching { PathParser().parsePathString(d).toPath() }.getOrNull()?.let(paths::add)
                    }
                }
            }
        }
        return Shapes(paths, width, height)
    }

    private fun draw(shapes: Shapes, width: Int, height: Int): ImageBitmap {
        val bitmap = ImageBitmap(width, height)
        val canvas = Canvas(bitmap)
        // fills the screen and crops what does not fit, from the middle
        val scale = max(width / shapes.width, height / shapes.height)
        canvas.translate((width - shapes.width * scale) / 2f, (height - shapes.height * scale) / 2f)
        canvas.scale(scale, scale)
        val paint = Paint().apply { isAntiAlias = true }
        shapes.paths.forEach { canvas.drawPath(it, paint) }
        return bitmap
    }
}

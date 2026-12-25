package com.whatsgo2.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Builds a full Material 3 colour scheme from one seed colour, in the spirit of Material's
 * "tonal spot" scheme. Colours are placed by tone (CIE L*, 0 = black, 100 = white) at a fixed
 * hue and chroma, so a role always sits at the same tone and the usual pairs (primary on
 * onPrimary, a container on its text) keep their contrast whatever the seed.
 *
 * CIELAB stands in for Material's HCT colour space here; tones match exactly and hues closely.
 */
internal object ToneGenerator {

    /** One hue at one chroma, at any tone. */
    class TonalPalette(private val hue: Double, private val chroma: Double) {
        fun tone(t: Int): Color = labColor(t.toDouble(), chroma, hue)
    }

    /** Hue (degrees) and chroma of a colour in CIELAB. */
    fun hueChroma(color: Color): Pair<Double, Double> {
        val (_, a, b) = toLab(color)
        val hue = Math.toDegrees(atan2(b, a)).let { if (it < 0) it + 360 else it }
        return hue to hypot(a, b)
    }

    /** The colour at tone 50 with this hue and chroma, as near as sRGB allows. */
    fun seedFrom(hue: Double, chroma: Double): Color = labColor(50.0, chroma, hue)

    fun scheme(seed: Color, dark: Boolean, base: ColorScheme): ColorScheme {
        val (hue, seedChroma) = hueChroma(seed)
        // keep a dull seed from making a grey app, and a loud one from glaring
        val p = TonalPalette(hue, seedChroma.coerceIn(36.0, 64.0))
        val s = TonalPalette(hue, 18.0)
        val t = TonalPalette((hue + 60) % 360, 30.0)
        val n = TonalPalette(hue, 4.0)
        val nv = TonalPalette(hue, 9.0)
        return if (!dark) base.copy(
            primary = p.tone(40), onPrimary = p.tone(100), primaryContainer = p.tone(90), onPrimaryContainer = p.tone(10),
            secondary = s.tone(40), onSecondary = s.tone(100), secondaryContainer = s.tone(90), onSecondaryContainer = s.tone(10),
            tertiary = t.tone(40), onTertiary = t.tone(100), tertiaryContainer = t.tone(90), onTertiaryContainer = t.tone(10),
            background = n.tone(98), onBackground = n.tone(10), surface = n.tone(98), onSurface = n.tone(10),
            surfaceVariant = nv.tone(90), onSurfaceVariant = nv.tone(30), outline = nv.tone(50), outlineVariant = nv.tone(80),
            surfaceDim = n.tone(87), surfaceBright = n.tone(98),
            surfaceContainerLowest = n.tone(100), surfaceContainerLow = n.tone(96), surfaceContainer = n.tone(94),
            surfaceContainerHigh = n.tone(92), surfaceContainerHighest = n.tone(90),
            inverseSurface = n.tone(20), inverseOnSurface = n.tone(95), inversePrimary = p.tone(80),
            surfaceTint = p.tone(40)
        ) else base.copy(
            primary = p.tone(80), onPrimary = p.tone(20), primaryContainer = p.tone(30), onPrimaryContainer = p.tone(90),
            secondary = s.tone(80), onSecondary = s.tone(20), secondaryContainer = s.tone(30), onSecondaryContainer = s.tone(90),
            tertiary = t.tone(80), onTertiary = t.tone(20), tertiaryContainer = t.tone(30), onTertiaryContainer = t.tone(90),
            background = n.tone(6), onBackground = n.tone(90), surface = n.tone(6), onSurface = n.tone(90),
            surfaceVariant = nv.tone(30), onSurfaceVariant = nv.tone(80), outline = nv.tone(60), outlineVariant = nv.tone(30),
            surfaceDim = n.tone(6), surfaceBright = n.tone(24),
            surfaceContainerLowest = n.tone(4), surfaceContainerLow = n.tone(10), surfaceContainer = n.tone(12),
            surfaceContainerHigh = n.tone(17), surfaceContainerHighest = n.tone(22),
            inverseSurface = n.tone(90), inverseOnSurface = n.tone(20), inversePrimary = p.tone(40),
            surfaceTint = p.tone(80)
        )
    }

    // ---- CIELAB (D65) <-> sRGB ----

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883

    private fun linear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun gamma(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
    private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    private fun fInv(t: Double) = if (t * t * t > 216.0 / 24389) t * t * t else (116 * t - 16) / (24389.0 / 27)

    private fun toLab(color: Color): Triple<Double, Double, Double> {
        val r = linear(color.red.toDouble())
        val g = linear(color.green.toDouble())
        val b = linear(color.blue.toDouble())
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val fx = f(x); val fy = f(y); val fz = f(z)
        return Triple(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    /** sRGB channels for a Lab colour, or null when it falls outside sRGB. */
    private fun rgb(l: Double, a: Double, b: Double): DoubleArray? {
        val fy = (l + 16) / 116
        val x = XN * fInv(fy + a / 500)
        val y = YN * fInv(fy)
        val z = ZN * fInv(fy - b / 200)
        val out = doubleArrayOf(
            3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
            -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
            0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        )
        return if (out.all { it in -1e-4..1.0001 }) out else null
    }

    /** The colour at [tone] and [hue]; chroma is lowered as far as needed to stay in sRGB. */
    private fun labColor(tone: Double, chroma: Double, hue: Double): Color {
        val h = Math.toRadians(hue)
        var lo = 0.0
        var hi = chroma
        var best = rgb(tone, 0.0, 0.0)!!
        rgb(tone, chroma * cos(h), chroma * sin(h))?.let { best = it; lo = chroma }
        while (hi - lo > 0.2) {
            val mid = (lo + hi) / 2
            val found = rgb(tone, mid * cos(h), mid * sin(h))
            if (found != null) { best = found; lo = mid } else hi = mid
        }
        return Color(
            gamma(best[0].coerceIn(0.0, 1.0)).toFloat(),
            gamma(best[1].coerceIn(0.0, 1.0)).toFloat(),
            gamma(best[2].coerceIn(0.0, 1.0)).toFloat()
        )
    }
}

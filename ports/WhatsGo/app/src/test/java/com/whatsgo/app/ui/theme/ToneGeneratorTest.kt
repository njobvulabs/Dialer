package com.whatsgo.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneGeneratorTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test fun everyTextPairIsReadableForAnySeed() {
        for (hue in 0 until 360 step 15) for (chroma in listOf(5.0, 40.0, 90.0)) for (dark in listOf(false, true)) {
            val seed = ToneGenerator.seedFrom(hue.toDouble(), chroma)
            val s = ToneGenerator.scheme(seed, dark, if (dark) darkColorScheme() else lightColorScheme())
            val pairs = mapOf(
                "primary" to (s.primary to s.onPrimary),
                "primaryContainer" to (s.primaryContainer to s.onPrimaryContainer),
                "secondaryContainer" to (s.secondaryContainer to s.onSecondaryContainer),
                "tertiaryContainer" to (s.tertiaryContainer to s.onTertiaryContainer),
                "surface" to (s.surface to s.onSurface),
                "variant on high" to (s.surfaceContainerHigh to s.onSurfaceVariant)
            )
            pairs.forEach { (name, pair) ->
                val ratio = contrast(pair.first, pair.second)
                assertTrue("$name at hue $hue chroma $chroma dark $dark is $ratio:1", ratio >= 4.5)
            }
        }
    }

    @Test fun aSeedKeepsItsHue() {
        val (hue, _) = ToneGenerator.hueChroma(ToneGenerator.seedFrom(150.0, 40.0))
        assertEquals(150.0, hue, 2.0)
    }
}

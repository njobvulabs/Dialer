package com.whatsgo2.app.ui.theme

import com.whatsgo2.app.R

import androidx.annotation.StringRes

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The seed of the default WhatsGo2 palette: a teal green. */
internal val DEFAULT_SEED = Color(0xFF1A8A6E)

/** Accent tones for one palette in one theme. Neutral surfaces always come from the base scheme. */
internal class Tones(
    val primary: Color, val onPrimary: Color,
    val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiaryContainer: Color, val onTertiaryContainer: Color
)

private fun tones(
    p: Long, op: Long, pc: Long, opc: Long, sc: Long, osc: Long, tc: Long, otc: Long
) = Tones(Color(p), Color(op), Color(pc), Color(opc), Color(sc), Color(osc), Color(tc), Color(otc))

/**
 * WHATSGO = the default: a teal green built by [ToneGenerator], with lightly tinted surfaces.
 * CUSTOM = built the same way from a colour the user picks.
 * MONO = the app's original black and white scheme (light = null, dark = null -> base scheme).
 */
enum class ColorPalette(
    @StringRes val labelRes: Int,
    val preview: Color,
    internal val light: Tones?,
    internal val dark: Tones?,
    /** Seed for a generated scheme; null for the fixed ones. */
    internal val seed: Color? = null
) {
    WHATSGO(R.string.ui_palette_whatsgo, DEFAULT_SEED, null, null, DEFAULT_SEED),
    CUSTOM(R.string.ui_palette_custom, DEFAULT_SEED, null, null, DEFAULT_SEED),
    MONO(R.string.ui_mono, Color(0xFF757575), null, null),
    GREEN(
        R.string.ui_green, Color(0xFF2E6B3A),
        tones(0xFF2E6B3A, 0xFFFFFFFF, 0xFFB3F1B8, 0xFF00210A, 0xFFD3E8D2, 0xFF0E1F12, 0xFFBCEBEE, 0xFF002022),
        tones(0xFF98D59F, 0xFF00390F, 0xFF135324, 0xFFB3F1B8, 0xFF3B4B3C, 0xFFD3E8D2, 0xFF1E4D52, 0xFFBCEBEE)
    ),
    BLUE(
        R.string.ui_blue, Color(0xFF2D5FA8),
        tones(0xFF2D5FA8, 0xFFFFFFFF, 0xFFD6E3FF, 0xFF001B3E, 0xFFDAE2F9, 0xFF131C2B, 0xFFF0DAF2, 0xFF241528),
        tones(0xFFA9C7FF, 0xFF002F65, 0xFF0F4686, 0xFFD6E3FF, 0xFF3F4759, 0xFFDAE2F9, 0xFF533F58, 0xFFF0DAF2)
    ),
    PURPLE(
        R.string.ui_purple, Color(0xFF6750A4),
        tones(0xFF6750A4, 0xFFFFFFFF, 0xFFE9DDFF, 0xFF22005D, 0xFFE8DEF8, 0xFF1D192B, 0xFFFFD8E4, 0xFF31111D),
        tones(0xFFCFBCFF, 0xFF381E72, 0xFF4F378A, 0xFFE9DDFF, 0xFF4A4458, 0xFFE8DEF8, 0xFF633B48, 0xFFFFD8E4)
    ),
    ROSE(
        R.string.ui_rose, Color(0xFFA43C5E),
        tones(0xFFA43C5E, 0xFFFFFFFF, 0xFFFFD9E1, 0xFF3F001A, 0xFFF5DDE2, 0xFF2B151A, 0xFFFFDCC2, 0xFF2E1500),
        tones(0xFFFFB0C6, 0xFF650B2F, 0xFF852646, 0xFFFFD9E1, 0xFF5A3F46, 0xFFF5DDE2, 0xFF5C3D1E, 0xFFFFDCC2)
    ),
    AMBER(
        R.string.ui_amber, Color(0xFFC58A00),
        tones(0xFF805600, 0xFFFFFFFF, 0xFFFFDEA6, 0xFF281900, 0xFFF4E0BB, 0xFF251A04, 0xFFD6E8C2, 0xFF0F2004),
        tones(0xFFF8BC4E, 0xFF432C00, 0xFF614000, 0xFFFFDEA6, 0xFF54452A, 0xFFF4E0BB, 0xFF3F4E2F, 0xFFD6E8C2)
    );

    companion object {
        fun fromKey(key: String?): ColorPalette =
            entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: WHATSGO
    }
}

/** Generated schemes tint their own surfaces, so dark mode keeps them instead of plain charcoal. */
internal val ColorPalette.generated: Boolean get() = seed != null

/** Static (non-wallpaper) scheme for a palette. [customSeed] is used by [ColorPalette.CUSTOM]. */
internal fun ColorPalette.colorScheme(dark: Boolean, customSeed: Color = DEFAULT_SEED): ColorScheme {
    val base = if (dark) DarkColors else LightColors
    seed?.let { own -> return ToneGenerator.scheme(if (this == ColorPalette.CUSTOM) customSeed else own, dark, base) }
    val t = (if (dark) this.dark else this.light) ?: return base
    val other = if (dark) this.light else this.dark
    return base.copy(
        primary = t.primary, onPrimary = t.onPrimary,
        primaryContainer = t.primaryContainer, onPrimaryContainer = t.onPrimaryContainer,
        secondary = t.onSecondaryContainer, onSecondary = t.secondaryContainer,
        secondaryContainer = t.secondaryContainer, onSecondaryContainer = t.onSecondaryContainer,
        tertiary = t.onTertiaryContainer, onTertiary = t.tertiaryContainer,
        tertiaryContainer = t.tertiaryContainer, onTertiaryContainer = t.onTertiaryContainer,
        inversePrimary = other?.primary ?: base.inversePrimary
    )
}

/**
 * Dark surface policy.
 * pureBlack: page and lowest containers are true black (OLED). Tonal elevation stays flat.
 * otherwise: static schemes get a lifted charcoal; wallpaper schemes keep their own surfaces.
 */
internal fun ColorScheme.withDarkSurfaces(pureBlack: Boolean, wallpaper: Boolean): ColorScheme {
    val black = Color.Black
    return if (pureBlack) {
        copy(
            background = black, surface = black, surfaceDim = black,
            surfaceContainerLowest = black,
            surfaceContainerLow = if (wallpaper) lerp(surfaceContainerLow, black, 0.5f) else surfaceContainerLow
        )
    } else if (wallpaper) {
        this
    } else {
        copy(
            background = Color(0xFF121212), surface = Color(0xFF121212), surfaceDim = Color(0xFF121212),
            surfaceBright = Color(0xFF3A3A3A),
            surfaceContainerLowest = Color(0xFF0E0E0E), surfaceContainerLow = Color(0xFF1A1A1A),
            surfaceContainer = Color(0xFF1E1E1E), surfaceContainerHigh = Color(0xFF282828),
            surfaceContainerHighest = Color(0xFF333333)
        )
    }
}

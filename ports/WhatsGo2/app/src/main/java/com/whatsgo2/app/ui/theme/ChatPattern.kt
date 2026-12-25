package com.whatsgo2.app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.whatsgo2.app.R

/** What colour the doodles are drawn in. */
enum class PatternTint(@StringRes val labelRes: Int) {
    AUTO(R.string.ui_pattern_tint_auto),
    LIGHT(R.string.ui_pattern_tint_light),
    DARK(R.string.ui_pattern_tint_dark)
}

/** A ready-made backdrop for the pattern. [colors] is empty for the one drawn from the app's own colours. */
enum class PatternPreset(val id: String, @StringRes val labelRes: Int, val colors: List<Long>) {
    THEME("theme", R.string.ui_pattern_theme, emptyList()),
    DUSK("dusk", R.string.ui_pattern_dusk, listOf(0xFF5B6EE1, 0xFF9B59B6)),
    OCEAN("ocean", R.string.ui_pattern_ocean, listOf(0xFF0F9DB5, 0xFF2E5BBA)),
    FOREST("forest", R.string.ui_pattern_forest, listOf(0xFF2E7D4F, 0xFF9CCC65)),
    SUNSET("sunset", R.string.ui_pattern_sunset, listOf(0xFFFF7E5F, 0xFFFEB47B)),
    BERRY("berry", R.string.ui_pattern_berry, listOf(0xFFB83280, 0xFF6A1B9A)),
    MINT("mint", R.string.ui_pattern_mint, listOf(0xFFA8E6CF, 0xFFDCEDC1)),
    GRAPHITE("graphite", R.string.ui_pattern_graphite, listOf(0xFF3A3F47, 0xFF1B1D21));

    companion object {
        fun byId(id: String): PatternPreset? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The pattern wallpaper for chats: doodles over a colour or gradient. [background] is either a
 * [PatternPreset] id or "custom:" followed by one or two ARGB colours separated by a comma
 * (two make a gradient, one is a plain colour).
 */
data class ChatPattern(
    val enabled: Boolean = true,
    val background: String = DEFAULT_BACKGROUND,
    val tint: PatternTint = PatternTint.AUTO,
    /** How strong the doodles are, 0 to 1. */
    val strength: Float = DEFAULT_STRENGTH,
    /** How much the whole wallpaper is darkened, 0 (not at all) to 1, as for image wallpapers. */
    val dim: Float = DEFAULT_DIM,
    /** Pure black behind the doodles, which saves power on OLED screens. */
    val amoled: Boolean = false
) {
    /** The colours behind the pattern: one for plain, two or more for a gradient. */
    fun backdrop(scheme: ColorScheme): List<Color> {
        if (amoled) return listOf(Color.Black)
        parseCustom(background)?.let { return it }
        val preset = PatternPreset.byId(background) ?: PatternPreset.THEME
        // follows the theme: soft pale colours with dark doodles in a light theme, deep ones with light doodles in a dark one
        if (preset.colors.isEmpty()) return listOf(scheme.primaryContainer, scheme.tertiaryContainer)
        return preset.colors.map { Color(it.toInt()) }
    }

    /** The doodle colour: white on a dark backdrop and black on a light one, unless chosen. */
    fun doodleColor(backdrop: List<Color>): Color = when (tint) {
        PatternTint.LIGHT -> Color.White
        PatternTint.DARK -> Color.Black
        PatternTint.AUTO -> if (backdrop.map { it.luminance() }.average() > 0.45) Color.Black else Color.White
    }

    companion object {
        const val DEFAULT_BACKGROUND = "theme"
        const val DEFAULT_STRENGTH = 0.13f
        const val DEFAULT_DIM = 0.35f
        const val CUSTOM_PREFIX = "custom:"

        fun custom(first: Color, second: Color?): String =
            CUSTOM_PREFIX + listOfNotNull(first, second).joinToString(",") { it.toArgb().toUInt().toString(16) }

        fun parseCustom(background: String): List<Color>? {
            if (!background.startsWith(CUSTOM_PREFIX)) return null
            val colors = background.removePrefix(CUSTOM_PREFIX).split(',')
                .mapNotNull { it.toUIntOrNull(16)?.let { argb -> Color(argb.toInt()) } }
            return colors.takeIf { it.isNotEmpty() }
        }
    }
}

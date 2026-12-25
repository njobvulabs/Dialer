package com.example.ui.screens.apps

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.feurtok.app.R as FeurtokR
import com.m4mental.forklite.R as ForkliteR
import com.whatsgo.app.R as WhatsgoR

/**
 * Brand artwork used by the launcher and other app surfaces.
 *
 * Native tools keep their Material glyph but gain a curated brand-coloured wash.
 * Web apps use a bundled monochrome Simple Icons mark on the same kind of wash,
 * so the launcher never needs a network fetch to draw an icon.
 */
data class AppArtworkSpec(
    val colors: List<Color>,
    @param:DrawableRes val logoRes: Int? = null,
    val monogram: String? = null,
    val fullBleedLogo: Boolean = false
)

object AppArtwork {
    private fun c(hex: Long): Color = Color(hex)

    private val gradients: Map<String, List<Color>> = mapOf(
        // Comms
        "phone" to listOf(c(0xFF16A34A), c(0xFF047857)),
        "contacts" to listOf(c(0xFF0284C7), c(0xFF0369A1)),
        "messages" to listOf(c(0xFF7C3AED), c(0xFF5B21B6)),
        "callstats" to listOf(c(0xFFF59E0B), c(0xFFB45309)),
        "contacttools" to listOf(c(0xFF0D9488), c(0xFF0F766E)),
        // Apps
        "files" to listOf(c(0xFFF59E0B), c(0xFFD97706)),
        "texteditor" to listOf(c(0xFF2563EB), c(0xFF1D4ED8)),
        "archivemanager" to listOf(c(0xFF8B5CF6), c(0xFF6D28D9)),
        "web" to listOf(c(0xFF0EA5E9), c(0xFF0369A1)),
        "camera" to listOf(c(0xFF475569), c(0xFF1E293B)),
        "audio" to listOf(c(0xFFEC4899), c(0xFFBE185D)),
        "video" to listOf(c(0xFFEF4444), c(0xFFB91C1C)),
        "notes" to listOf(c(0xFFEAB308), c(0xFFCA8A04)),
        "calendar" to listOf(c(0xFF3B82F6), c(0xFF1D4ED8)),
        "scanpdf" to listOf(c(0xFFF97316), c(0xFFC2410C)),
        "gallery" to listOf(c(0xFFA855F7), c(0xFF7E22CE)),
        "imageeditor" to listOf(c(0xFF14B8A6), c(0xFF0F766E)),
        "downloads" to listOf(c(0xFF22C55E), c(0xFF15803D)),
        "downloader" to listOf(c(0xFFDC2626), c(0xFF991B1B)),
        "trash" to listOf(c(0xFF64748B), c(0xFF334155)),
        // Tools
        "bible" to listOf(c(0xFF7C2D12), c(0xFF431407)),
        "hymns" to listOf(c(0xFFB45309), c(0xFF78350F)),
        "flashlight" to listOf(c(0xFFFACC15), c(0xFFA16207)),
        "recorder" to listOf(c(0xFFE11D48), c(0xFF9F1239)),
        "screenrecorder" to listOf(c(0xFFBE123C), c(0xFF881337)),
        "radio" to listOf(c(0xFF0891B2), c(0xFF155E75)),
        "calculator" to listOf(c(0xFF4F46E5), c(0xFF312E81)),
        "stopwatch" to listOf(c(0xFF0F766E), c(0xFF134E4A)),
        "btinput" to listOf(c(0xFF1D4ED8), c(0xFF172554)),
        "vnc" to listOf(c(0xFF334155), c(0xFF0F172A)),
        "wifishare" to listOf(c(0xFF0EA5E9), c(0xFF075985)),
        "samba" to listOf(c(0xFF059669), c(0xFF064E3B)),
        "ocr" to listOf(c(0xFFEA580C), c(0xFF9A3412)),
        "qrscanner" to listOf(c(0xFF111827), c(0xFF374151)),
        "vault" to listOf(c(0xFFCA8A04), c(0xFF713F12)),
        "apkbackup" to listOf(c(0xFF16A34A), c(0xFF14532D)),
        "deviceinfo" to listOf(c(0xFF2563EB), c(0xFF1E3A8A)),
        // Emulators
        "sandbox" to listOf(c(0xFF34D399), c(0xFF065F46)),
        "terminal" to listOf(c(0xFF111827), c(0xFF020617)),
        "mpvex" to listOf(c(0xFF5C6BC0), c(0xFF283593)),
        "forklite" to listOf(c(0xFF1877F2), c(0xFF0A4FB5)),
        "whatsgo" to listOf(c(0xFF25D366), c(0xFF075E54)),
        "feurtok" to listOf(c(0xFF111111), c(0xFF2B2B2B)),
        // System
        "launchersettings" to listOf(c(0xFF64748B), c(0xFF1E293B)),
        "assistantsettings" to listOf(c(0xFF8B5CF6), c(0xFF3B0764)),
        "settings" to listOf(c(0xFF475569), c(0xFF0F172A)),
        "webappcreator" to listOf(c(0xFF6366F1), c(0xFF312E81)),
        // Web apps
        "whatsapp" to listOf(c(0xFF25D366), c(0xFF128C7E)),
        "whatsapp2" to listOf(c(0xFF25D366), c(0xFF128C7E)),
        "telegram" to listOf(c(0xFF2AABEE), c(0xFF1E7FB8)),
        "facebook" to listOf(c(0xFF1877F2), c(0xFF0A4FB5)),
        "youtube" to listOf(c(0xFFFF0033), c(0xFFB3001F)),
        "tiktok" to listOf(c(0xFF25F4EE), c(0xFFFE2C55)),
        "gemini" to listOf(c(0xFF4285F4), c(0xFF9B72CB), c(0xFFD96570)),
        "perplexity" to listOf(c(0xFF20808D), c(0xFF155E66)),
        "chatgpt" to listOf(c(0xFF10A37F), c(0xFF0A6B54)),
        "grok" to listOf(c(0xFF1F2937), c(0xFF000000)),
        "aistudio" to listOf(c(0xFF4285F4), c(0xFF7C4DFF), c(0xFFD96570)),
        "classroom" to listOf(c(0xFF0F9D58), c(0xFF075E37)),
        "meet" to listOf(c(0xFF00832D), c(0xFF005C20)),
        "gmail" to listOf(c(0xFFEA4335), c(0xFFB31412))
    )

    private val logos: Map<String, Int> = mapOf(
        "mpvex" to R.drawable.ic_ported_mpvex,
        "newpipe" to R.drawable.ic_ported_newpipe,
        "forklite" to ForkliteR.mipmap.ic_launcher_foreground,
        "whatsgo" to WhatsgoR.drawable.ic_launcher_foreground,
        "feurtok" to FeurtokR.drawable.ic_launcher_foreground,
        "whatsapp" to R.drawable.ic_brand_whatsapp,
        "whatsapp2" to R.drawable.ic_brand_whatsapp,
        "telegram" to R.drawable.ic_brand_telegram,
        "facebook" to R.drawable.ic_brand_facebook,
        "youtube" to R.drawable.ic_brand_youtube,
        "tiktok" to R.drawable.ic_brand_tiktok,
        "gemini" to R.drawable.ic_brand_gemini,
        "perplexity" to R.drawable.ic_brand_perplexity,
        "chatgpt" to R.drawable.ic_brand_chatgpt,
        "grok" to R.drawable.ic_brand_grok,
        "classroom" to R.drawable.ic_brand_classroom,
        "meet" to R.drawable.ic_brand_meet,
        "gmail" to R.drawable.ic_brand_gmail
    )

    private val fullBleedLogos = setOf("mpvex", "newpipe", "forklite", "whatsgo", "feurtok")

    private val fallbackWashes = listOf(
        listOf(c(0xFF2563EB), c(0xFF1E3A8A)),
        listOf(c(0xFF0891B2), c(0xFF164E63)),
        listOf(c(0xFF7C3AED), c(0xFF4C1D95)),
        listOf(c(0xFF059669), c(0xFF064E3B)),
        listOf(c(0xFFEA580C), c(0xFF7C2D12)),
        listOf(c(0xFFDB2777), c(0xFF831843)),
        listOf(c(0xFF475569), c(0xFF0F172A))
    )

    fun forId(id: String, title: String = ""): AppArtworkSpec {
        if (id.startsWith("customweb")) {
            val index = id.removePrefix("customweb").toIntOrNull() ?: 0
            return AppArtworkSpec(
                colors = fallbackWashes[(index - 1).coerceAtLeast(0) % fallbackWashes.size],
                monogram = monogramFor(title.ifBlank { "Web" })
            )
        }
        if (id == "aistudio") {
            return AppArtworkSpec(colors = gradients.getValue("aistudio"), monogram = "AI")
        }
        val colors = gradients[id] ?: fallbackWashes[(id.hashCode() and 0x7fffffff) % fallbackWashes.size]
        val logo = logos[id]
        return AppArtworkSpec(colors = colors, logoRes = logo, fullBleedLogo = logo != null && id in fullBleedLogos)
    }

    fun monogramFor(label: String): String {
        val words = label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            words.isEmpty() -> "APP"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
    }
}

package com.whatsgo2.app.ui.settings

import androidx.annotation.StringRes
import com.whatsgo2.app.R

/**
 * Someone credited on the About screen. The photo and bio come from their GitHub profile.
 * Tapping them lists their links: GitHub first, then each of the others that isn't blank.
 */
data class Contributor(
    val name: String,
    @StringRes val role: Int,
    val github: String,
    val instagram: String = "",
    val telegram: String = "",
    val linkedin: String = ""
) {
    val githubUrl get() = "https://github.com/$github"
    val avatarUrl get() = "$githubUrl.png?size=192"
}

/** Project links and credits. */
object AboutInfo {
    // The Website button says "Coming soon" while this is blank. Planned: https://itsadithyan.online
    const val WEBSITE_URL = ""
    const val TELEGRAM_URL = "https://t.me/adthy_an"
    const val SUPPORT_CHAT_URL = "https://t.me/whatsgocommunity"
    const val STAR_URL = "https://github.com/adithyanlabs/WhatsGo"
    const val STAR_API_URL = "https://api.github.com/repos/adithyanlabs/WhatsGo"

    // Support methods. The support button appears once either one is set.
    const val UPI_ID = "adithyanr@kotakbank"
    const val SPONSOR_URL = "https://ko-fi.com/adithyanr"
    val supportConfigured get() = UPI_ID.isNotBlank() || SPONSOR_URL.isNotBlank()

    // Add a person's other links here, for example: instagram = "https://instagram.com/name"
    val creator = Contributor("Adithyan", R.string.about_lead_developer, github = "adithyanlabs", telegram = TELEGRAM_URL)
    val collaborators = listOf(
        Contributor("Shijil", R.string.about_role_tester_sponsor, github = "mask-sir")
    )
}

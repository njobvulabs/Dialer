package com.whatsgo2.app.core.support

import android.content.Context

/**
 * What the support prompt remembers between launches. Days are epoch days in the user's time zone.
 * [nextEligibleDay] is the first day the prompt may appear again.
 */
data class SupportPromptState(
    val activeDays: Int = 0,
    val lastActiveDay: Long = -1,
    val nextEligibleDay: Long = 0,
    val dismissals: Int = 0,
    val lastSeenVersion: Long = 0,
    val updatePending: Boolean = false
)

/**
 * When to ask for support. The aim is to ask rarely and only people who already use the app:
 *  - never in the first days after install, and only after the app has been opened on several days;
 *  - sooner, but still not on day one, when the user has just updated;
 *  - at most once every two weeks, backing off 30, 60 and 120 days each time it is dismissed,
 *    and stopping for good after the third dismissal;
 *  - half a year of quiet after the user opens the support screen.
 */
object SupportPromptPolicy {
    const val MIN_DAYS_SINCE_INSTALL = 7
    const val MIN_ACTIVE_DAYS = 4
    const val UPDATE_MIN_DAYS_SINCE_INSTALL = 3
    const val UPDATE_MIN_ACTIVE_DAYS = 2
    const val MAX_DISMISSALS = 3
    const val UNANSWERED_GAP_DAYS = 14
    const val SUPPORTED_GAP_DAYS = 180
    private val dismissGapDays = intArrayOf(30, 60, 120)

    /** Call once per app start. */
    fun recordLaunch(s: SupportPromptState, today: Long, versionCode: Long): SupportPromptState = s.copy(
        activeDays = if (s.lastActiveDay == today) s.activeDays else s.activeDays + 1,
        lastActiveDay = today,
        lastSeenVersion = versionCode,
        updatePending = s.updatePending || s.lastSeenVersion in 1 until versionCode
    )

    fun shouldShow(s: SupportPromptState, today: Long, installDay: Long): Boolean {
        if (s.dismissals >= MAX_DISMISSALS || today < s.nextEligibleDay) return false
        val daysSinceInstall = today - installDay
        return if (s.updatePending) {
            daysSinceInstall >= UPDATE_MIN_DAYS_SINCE_INSTALL && s.activeDays >= UPDATE_MIN_ACTIVE_DAYS
        } else {
            daysSinceInstall >= MIN_DAYS_SINCE_INSTALL && s.activeDays >= MIN_ACTIVE_DAYS
        }
    }

    /** The prompt appeared. If the user never answers, it waits two weeks. */
    fun onShown(s: SupportPromptState, today: Long) =
        s.copy(nextEligibleDay = today + UNANSWERED_GAP_DAYS, updatePending = false)

    fun onDismissed(s: SupportPromptState, today: Long): SupportPromptState {
        val count = s.dismissals + 1
        val gap = dismissGapDays[(count - 1).coerceAtMost(dismissGapDays.lastIndex)]
        return s.copy(dismissals = count, nextEligibleDay = today + gap)
    }

    fun onSupportOpened(s: SupportPromptState, today: Long) =
        s.copy(nextEligibleDay = today + SUPPORTED_GAP_DAYS)
}

/** Kept in its own preferences file so logging out, which clears the app settings, doesn't reset it. */
class SupportPromptStore(context: Context) {
    private val prefs = context.getSharedPreferences("support_prompt", Context.MODE_PRIVATE)

    fun load() = SupportPromptState(
        activeDays = prefs.getInt("active_days", 0),
        lastActiveDay = prefs.getLong("last_active_day", -1),
        nextEligibleDay = prefs.getLong("next_eligible_day", 0),
        dismissals = prefs.getInt("dismissals", 0),
        lastSeenVersion = prefs.getLong("last_seen_version", 0),
        updatePending = prefs.getBoolean("update_pending", false)
    )

    fun save(s: SupportPromptState) {
        prefs.edit()
            .putInt("active_days", s.activeDays)
            .putLong("last_active_day", s.lastActiveDay)
            .putLong("next_eligible_day", s.nextEligibleDay)
            .putInt("dismissals", s.dismissals)
            .putLong("last_seen_version", s.lastSeenVersion)
            .putBoolean("update_pending", s.updatePending)
            .apply()
    }
}

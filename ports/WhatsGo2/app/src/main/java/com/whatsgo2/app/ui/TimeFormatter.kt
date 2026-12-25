package com.whatsgo2.app.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.whatsgo2.app.R
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The one place timestamps become text. Models carry epoch time; screens format at the edge.
 * Respects the system 24-hour setting and the current locale.
 */
object TimeFormatter {
    /** "14:05" or "2:05 PM", following the system 24-hour setting. */
    fun clock(context: Context, epochMs: Long): String =
        if (epochMs <= 0L) "" else DateFormat.getTimeFormat(context).format(Date(epochMs))

    /** Chat list column: time today, "Yesterday", weekday this week, else a short date. */
    fun chatList(context: Context, epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return ""
        return when (val days = daysBetween(epochMs, nowMs)) {
            0L -> clock(context, epochMs)
            1L -> context.getString(R.string.ui_yesterday)
            in 2L..6L -> skeleton("EEE", epochMs)
            else -> if (days < 0L) clock(context, epochMs) else DateFormat.getDateFormat(context).format(Date(epochMs))
        }
    }

    /** Day separator in a conversation: "Today", "Yesterday", weekday, else "3 Mar 2026". */
    fun dayHeader(context: Context, epochMs: Long, nowMs: Long = System.currentTimeMillis()): String =
        when (daysBetween(epochMs, nowMs)) {
            0L -> context.getString(R.string.ui_today)
            1L -> context.getString(R.string.ui_yesterday)
            in 2L..6L -> skeleton("EEEE", epochMs)
            else -> date(epochMs)
        }

    /** "last seen today at 2:05 PM" style presence subtitle. */
    fun lastSeen(context: Context, epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val time = clock(context, epochMs)
        return when (daysBetween(epochMs, nowMs)) {
            0L -> context.getString(R.string.ui_last_seen_today, time)
            1L -> context.getString(R.string.ui_last_seen_yesterday, time)
            else -> context.getString(R.string.ui_last_seen_on, date(epochMs), time)
        }
    }

    /** Status age: "Just now", "5m ago", "3h ago", else "Yesterday". */
    fun relative(context: Context, epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = (nowMs - epochMs).coerceAtLeast(0L)
        return when {
            diff < 60_000L -> context.getString(R.string.ui_just_now)
            diff < 3_600_000L -> context.getString(R.string.ui_minutes_ago, diff / 60_000L)
            diff < 86_400_000L -> context.getString(R.string.ui_hours_ago, diff / 3_600_000L)
            else -> context.getString(R.string.ui_yesterday)
        }
    }

    /** Medium date without time, e.g. "3 Mar 2026". */
    fun date(epochMs: Long): String = skeleton("dMMMyyyy", epochMs)

    /** Date and time with seconds, for message info. */
    fun dateTime(context: Context, epochMs: Long): String =
        DateUtils.formatDateTime(
            context, epochMs,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME
        )

    private fun skeleton(pattern: String, epochMs: Long): String {
        val locale = Locale.getDefault()
        return java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, pattern), locale).format(Date(epochMs))
    }

    /** Calendar days from [epochMs] to [nowMs] in the local time zone (0 = same day). */
    internal fun daysBetween(epochMs: Long, nowMs: Long): Long {
        val a = Calendar.getInstance().apply { timeInMillis = epochMs; startOfDay() }
        val b = Calendar.getInstance().apply { timeInMillis = nowMs; startOfDay() }
        return Math.round((b.timeInMillis - a.timeInMillis) / 86_400_000.0)
    }

    private fun Calendar.startOfDay() {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
}

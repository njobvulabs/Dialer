package com.whatsgo2.app.core

import android.content.Context
import android.text.format.Formatter

/** "1.2 MB / 5.4 MB" for a transfer of [total] bytes at [percent], or null when the size isn't known. */
internal fun transferLabel(context: Context, percent: Int, total: Long): String? =
    if (total <= 0L) null else bytesLabel(context, total * percent.coerceIn(0, 100) / 100, total)

internal fun bytesLabel(context: Context, done: Long, total: Long): String =
    "${Formatter.formatShortFileSize(context, done)} / ${Formatter.formatShortFileSize(context, total)}"

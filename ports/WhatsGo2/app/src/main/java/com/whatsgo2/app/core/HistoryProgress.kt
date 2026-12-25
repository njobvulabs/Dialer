package com.whatsgo2.app.core

/**
 * How far the history sync has got after another chunk. WhatsApp can deliver chunks out of
 * order, and some carry no progress of their own, so the figure never goes backwards.
 */
internal fun advanceHistoryProgress(current: Int?, reported: Long): Int? =
    if (reported !in 0L..100L) current else maxOf(reported.toInt(), current ?: 0)

package com.whatsgo2.app.core

/** How much chat history to ask the phone for when linking. */
enum class HistoryRange(val key: String, val full: Boolean, val days: Int) {
    /** What WhatsApp Web asks for: recent chats, roughly the last few months. */
    RECENT("recent", false, 0),
    MONTH("days_30", true, 30),
    YEAR("days_365", true, 365),
    EVERYTHING("full", true, 0);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: RECENT
    }
}

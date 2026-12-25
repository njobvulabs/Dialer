package com.whatsgo2.app.core

/**
 * Media visibility: whether received photos and videos are also saved to the phone's gallery when
 * they are downloaded. There is one switch for all chats, which a chat may override.
 */
const val MEDIA_VISIBILITY_KEY = "media_visibility"

/** What a chat stores to override the switch; anything else follows it. */
const val MEDIA_VISIBILITY_ON = "on"
const val MEDIA_VISIBILITY_OFF = "off"

fun chatMediaVisibilityKey(chatJid: String) = "$MEDIA_VISIBILITY_KEY:$chatJid"

fun isMediaVisible(forAll: Boolean, forChat: String): Boolean = when (forChat) {
    MEDIA_VISIBILITY_ON -> true
    MEDIA_VISIBILITY_OFF -> false
    else -> forAll
}

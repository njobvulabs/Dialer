package com.whatsgo2.app.core

/** Experimental: voice notes are sent with a length of the user's choosing instead of their real one. Off by default. */
const val FAKE_VOICE_SECONDS_KEY = "fake_voice_seconds_on"

/** The length to send, in seconds, kept as the digits typed. */
const val FAKE_VOICE_SECONDS_VALUE_KEY = "fake_voice_seconds"

/** The largest length a message can carry: WhatsApp's field is an unsigned 32-bit number. */
const val MAX_VOICE_SECONDS = 4_294_967_295L

/** The seconds typed, or null when it is empty, not a number, below 1, or above [MAX_VOICE_SECONDS]. */
fun parseFakeVoiceSeconds(text: String): Long? = text.trim().toLongOrNull()?.takeIf { it in 1..MAX_VOICE_SECONDS }

/**
 * The seconds a voice note is sent with: the chosen length while the setting is on and has a usable
 * value, otherwise the real one. Only the number shown to the receiver changes, not the sound.
 */
fun voiceSecondsToSend(real: Long, enabled: Boolean, custom: Long?): Long = if (enabled && custom != null) custom else real

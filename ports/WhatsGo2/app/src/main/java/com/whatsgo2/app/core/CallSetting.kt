package com.whatsgo2.app.core

/** Whether calls work in the app: incoming calls ring and calls can be placed. Off by default. */
const val CALLS_ENABLED_KEY = "calls_enabled"

/**
 * Connect as a web browser instead of an Android companion. Calls may connect better that way, but
 * WhatsApp does not send view-once content to a browser. Off by default.
 */
const val BROWSER_LOGIN_KEY = "browser_login"

/**
 * Turns calls on or off together with the browser login they need: calls only connect with it, and
 * turning calls off puts the Android login back, so view-once content arrives again.
 */
suspend fun com.whatsgo2.app.data.SettingsRepository.setCallsEnabled(on: Boolean) {
    setBoolean(CALLS_ENABLED_KEY, on)
    setBoolean(BROWSER_LOGIN_KEY, on)
}

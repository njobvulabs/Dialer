package com.whatsgo2.app.core

/** Whether calls work in the app: incoming calls ring and calls can be placed. Off by default. */
const val CALLS_ENABLED_KEY = "calls_enabled"

/**
 * Connect as a web browser instead of an Android companion. Calls may connect better that way, but
 * WhatsApp does not send view-once content to a browser. Off by default.
 */

suspend fun com.whatsgo2.app.data.SettingsRepository.setCallsEnabled(on: Boolean) {
    setBoolean(CALLS_ENABLED_KEY, on)
    if (on) com.whatsgo2.app.push.PushSetup.enableForCalls(appContext, userAction = true)
}

const val CALL_WAKE_KEY = "call_wake_on_push"
const val CALL_RING_KEY = "call_ring_sound"
const val CALL_VIBRATE_KEY = "call_vibrate"
const val CALL_FULL_SCREEN_KEY = "call_full_screen"
const val CALL_MISSED_ALERT_KEY = "call_missed_alert"

const val CALL_REJECT_MODE_KEY = "call_reject_mode"
const val CALL_REJECT_USERS_KEY = "call_reject_users"
const val CALL_BUSY_MODE_KEY = "call_busy_mode"
const val CALL_BUSY_USERS_KEY = "call_busy_users"

const val CALL_VM_MODE_KEY = "call_voicemail_mode"
const val CALL_VM_USERS_KEY = "call_voicemail_users"
const val CALL_VM_DELAY_KEY = "call_voicemail_delay"
const val CALL_VM_MAX_KEY = "call_voicemail_max"
const val CALL_VM_TEXT_KEY = "call_voicemail_text"
const val CALL_VM_GREETING_REC_KEY = "call_voicemail_record_greeting"
const val CALL_VM_BEEP_KEY = "call_voicemail_beep"
const val CALL_VM_SOURCE_KEY = "call_voicemail_greeting_source"
const val CALL_VM_RECORD_KEY = "call_voicemail_record_from"
const val CALL_VM_RECORD_BEEP = "beep"
const val CALL_VM_RECORD_ANSWER = "answer"

const val CALL_RULE_OFF = "off"
const val CALL_RULE_ALL = "all"
const val CALL_RULE_SELECTED = "selected"

class CallRule(val mode: String, val users: Set<String>) {
    fun matches(user: String) = mode == CALL_RULE_ALL || (mode == CALL_RULE_SELECTED && user in users)
}

fun callRulesJson(reject: CallRule, busy: CallRule): String {
    fun one(rule: CallRule) = org.json.JSONObject()
        .put("mode", rule.mode)
        .put("users", org.json.JSONArray(rule.users.toList()))
    return org.json.JSONObject().put("reject", one(reject)).put("busy", one(busy)).toString()
}

suspend fun com.whatsgo2.app.data.SettingsRepository.callRule(modeKey: String, usersKey: String): CallRule {
    return CallRule(getString(modeKey, CALL_RULE_OFF), getStringSet(usersKey))
}

object CallPrefs {
    @Volatile var reject = CallRule(CALL_RULE_OFF, emptySet())
    @Volatile var busy = CallRule(CALL_RULE_OFF, emptySet())
    @Volatile var voicemail = CallRule(CALL_RULE_OFF, emptySet())
    @Volatile var voicemailDelaySec = 20
    @Volatile var voicemailMaxSec = 60
    @Volatile var voicemailRecordFromAnswer = false
    @Volatile var voicemailBeep = true
    @Volatile var voicemailRecordGreeting = true
    @Volatile var ring = true
    @Volatile var vibrate = true
    @Volatile var fullScreen = true
    @Volatile var missedAlert = true
}

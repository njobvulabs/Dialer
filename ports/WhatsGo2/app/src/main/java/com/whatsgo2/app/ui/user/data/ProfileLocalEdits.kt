package com.whatsgo2.app.ui.user.data

import android.content.Context

/**
 * Remembers which profile fields the user changed on this device and hasn't synced to the server.
 * While a flag is set, server pushes (ChatSession.prefetchProfile, own-name events) must not overwrite the field.
 * TODO(server-sync): clear a flag once the matching push to the server succeeds.
 */
object ProfileLocalEdits {
    enum class Field { NAME, ABOUT, AVATAR }

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences("whatsgo2_profile_edits", Context.MODE_PRIVATE)

    fun isEdited(c: Context, f: Field): Boolean = prefs(c).getBoolean(f.name, false)
    fun mark(c: Context, f: Field) = prefs(c).edit().putBoolean(f.name, true).apply()
    fun clear(c: Context, f: Field) = prefs(c).edit().remove(f.name).apply()
    fun clearAll(c: Context) = prefs(c).edit().clear().apply()
}
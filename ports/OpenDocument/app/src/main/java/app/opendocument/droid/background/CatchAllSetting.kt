package app.opendocument.droid.background

import android.content.Context

/** Embedded host edition: file-type aliases are disabled in the manifest. */
object CatchAllSetting {

    fun applyOnLaunch(context: Context): Boolean = false

    fun isEnabled(context: Context): Boolean = false

    fun setEnabled(context: Context, enabled: Boolean) = Unit
}

package com.whatsgo2.app.ui.theme

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Asks the system for the display's highest refresh rate at the current resolution.
 * Android cannot truly force a rate: battery saver, thermal limits and per-device policy can still lower it.
 */
object RefreshRate {

    private fun defaultDisplay(context: Context): Display? =
        (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
            ?.getDisplay(Display.DEFAULT_DISPLAY)

    private fun bestMode(display: Display): Display.Mode? {
        val cur = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate }
    }

    /** Highest refresh rate (Hz) offered at the current resolution; 60 if unknown. */
    fun maxRate(context: Context): Float =
        defaultDisplay(context)?.let { bestMode(it)?.refreshRate } ?: 60f

    fun isSupported(context: Context): Boolean = maxRate(context) >= 90f

    fun apply(activity: Activity, enabled: Boolean) {
        val window = activity.window
        val lp = window.attributes
        val mode = if (enabled) defaultDisplay(activity)?.let { bestMode(it) } else null
        val modeId = mode?.modeId ?: 0
        val rate = mode?.refreshRate ?: 0f
        if (lp.preferredDisplayModeId != modeId || lp.preferredRefreshRate != rate) {
            lp.preferredDisplayModeId = modeId
            lp.preferredRefreshRate = rate
            window.attributes = lp
        }
    }
}
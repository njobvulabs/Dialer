package org.schabi.newpipe

import android.content.Context
import androidx.preference.PreferenceManager
import leakcanary.LeakCanary

object DebugLeakCanaryConfig {
    @JvmStatic
    fun apply(context: Context) {
        LeakCanary.config = LeakCanary.config.copy(
            dumpHeap = PreferenceManager.getDefaultSharedPreferences(context).getBoolean(
                context.getString(R.string.allow_heap_dumping_key),
                false
            )
        )
    }
}

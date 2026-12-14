package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import com.example.R

object ShortcutUtil {

    const val SHORTCUT_ID_PREFIX = "sandbox_"
    const val SHORTCUT_ACTION = "com.example.action.LAUNCH_SANDBOX"

    fun createShortcut(context: Context, packageName: String, label: String) {
        val shortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!shortcutManager.isRequestPinShortcutSupported) return
            val shortcut = ShortcutInfo.Builder(context, "$SHORTCUT_ID_PREFIX$packageName")
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(
                    Intent(SHORTCUT_ACTION)
                        .setPackage(context.packageName)
                        .putExtra("launch_sandbox_app", packageName)
                )
                .build()
            shortcutManager.requestPinShortcut(shortcut, null)
        }
    }
}

package com.example.ui.screens.sandbox

import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File

object SandboxDefaultApks {
    val defaultApkFiles: List<File> = listOf(
        File("ports/sandbox_default_apks/PPSSPP.apk"),
        File("ports/sandbox_default_apks/armbat.apk"),
    )
    val defaultApkPackageNames: Map<String, String> = mapOf(
        "PPSSPP.apk" to "org.ppsspp.ppsspp",
        "armbat.apk" to "dev.armbat",
    )

    fun isInstalled(context: Context, packageName: String, userId: Int): Boolean {
        return runCatching { BlackBoxCore.get().isInstalled(packageName, userId) }.getOrDefault(false)
    }

    fun installMissing(context: Context, userId: Int): Boolean {
        var allInstalled = true
        for (file in defaultApkFiles) {
            val packageName = defaultApkPackageNames[file.name] ?: continue
            if (isInstalled(context, packageName, userId)) continue
            val result = runCatching { BlackBoxCore.get().installPackageAsUser(file, userId) }.getOrNull()
            if (result == null || !result.success) {
                allInstalled = false
                continue
            }
        }
        return allInstalled
    }
}

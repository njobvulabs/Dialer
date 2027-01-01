package com.example.ui.screens.sandbox

import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File
import java.io.FileOutputStream

object SandboxDefaultApks {
    val defaultApkAssets: List<String> = listOf(
        "sandbox_default_apks/PPSSPP.apk",
        "sandbox_default_apks/armbat.apk",
    )
    val defaultApkPackageNames: Map<String, String> = mapOf(
        "PPSSPP.apk" to "org.ppsspp.ppsspp",
        "armbat.apk" to "dev.armbat",
    )

    fun resolveApkFile(context: Context, assetPath: String): File? {
        val name = assetPath.substringAfterLast('/')
        val file = File(context.cacheDir, "sandbox_default_apks/$name")
        return runCatching {
            file.parentFile?.mkdirs()
            val input = context.assets.open(assetPath)
            FileOutputStream(file).use { output ->
                val buf = ByteArray(64 * 1024)
                var n = input.read(buf)
                while (n > 0) {
                    output.write(buf, 0, n)
                    n = input.read(buf)
                }
            }
            file
        }.getOrNull()
    }

    fun isInstalled(context: Context, packageName: String, userId: Int): Boolean {
        return runCatching { BlackBoxCore.get().isInstalled(packageName, userId) }.getOrDefault(false)
    }

    fun installMissing(context: Context, userId: Int): Boolean {
        var allInstalled = true
        for (asset in defaultApkAssets) {
            val name = asset.substringAfterLast('/')
            val packageName = defaultApkPackageNames[name] ?: continue
            if (isInstalled(context, packageName, userId)) continue
            val file = resolveApkFile(context, asset)
            if (file == null || !file.exists()) {
                allInstalled = false
                continue
            }
            val result = runCatching { BlackBoxCore.get().installPackageAsUser(file, userId) }.getOrNull()
            if (result == null || !result.success) {
                allInstalled = false
                continue
            }
        }
        return allInstalled
    }
}

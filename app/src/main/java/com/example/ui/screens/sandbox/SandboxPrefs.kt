package com.example.ui.screens.sandbox

import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore

object SandboxPrefs {
    private const val PREFS = "sandbox"
    private const val KEY_DEFAULT_FOLDERS = "default_shared_folders"
    private const val KEY_APPLY_DEFAULTS_ON_INSTALL = "apply_default_folders_on_install"
    private const val KEY_CONFIRM_BEFORE_STOP = "confirm_before_stop"
    private const val KEY_KEEP_SAF_BRIDGE = "keep_saf_bridge_with_any_shared_folder"
    private const val KEY_SELECTED_USER = "selected_user"
    private const val KEY_STOP_APPS_ON_LEAVE = "stop_apps_on_leave"
    private const val KEY_EXIT_OVERLAY_ENABLED = "exit_overlay_enabled"
    private const val KEY_EXIT_OVERLAY_X = "exit_overlay_x"
    private const val KEY_EXIT_OVERLAY_Y = "exit_overlay_y"
    private const val KEY_HIDE_ROOT = "hide_root"
    private const val KEY_DISABLE_FLAG_SECURE = "disable_flag_secure"
    private const val KEY_REQUEST_INSTALL_PACKAGE = "request_install_package"
    private const val KEY_HOST_SIGNING_FALLBACK = "host_signing_fallback"
    private const val KEY_INSTALL_DEFAULT_APKS = "install_default_apks"
    private const val KEY_PROFILE = "profile_"
    private const val KEY_LAUNCH_OPTIONS = "launch_options_"
    private const val KEY_PER_APP = "per_app_"
    private const val KEY_DATA_TOOLS = "data_tools_"
    private const val KEY_COMPAT_TOGGLES = "compat_toggles_"
    private const val KEY_LAUNCH_PROFILE = "launch_profile_"
    private const val KEY_DIAGNOSTICS = "diagnostics_"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaultSharedFolders(context: Context): Set<String> {
        val prefs = prefs(context)
        if (!prefs.contains(KEY_DEFAULT_FOLDERS)) return SandboxStorageFolders.KNOWN
        val stored = prefs.getStringSet(KEY_DEFAULT_FOLDERS, emptySet()).orEmpty()
        return stored.filter { it in SandboxStorageFolders.ALL }.toSet()
    }

    fun setDefaultSharedFolders(context: Context, folders: Set<String>) {
        prefs(context).edit()
            .putStringSet(KEY_DEFAULT_FOLDERS, folders.filter { it in SandboxStorageFolders.ALL }.toSet())
            .apply()
    }

    fun applyDefaultsOnInstall(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APPLY_DEFAULTS_ON_INSTALL, false)

    fun setApplyDefaultsOnInstall(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APPLY_DEFAULTS_ON_INSTALL, enabled).apply()
    }

    fun confirmBeforeStop(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRM_BEFORE_STOP, false)

    fun setConfirmBeforeStop(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONFIRM_BEFORE_STOP, enabled).apply()
    }

    fun keepSafBridge(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEP_SAF_BRIDGE, true)

    fun setKeepSafBridge(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEP_SAF_BRIDGE, enabled).apply()
    }

    fun selectedUser(context: Context): Int =
        prefs(context).getInt(KEY_SELECTED_USER, 0).coerceAtLeast(0)

    fun setSelectedUser(context: Context, userId: Int) {
        prefs(context).edit().putInt(KEY_SELECTED_USER, userId.coerceAtLeast(0)).apply()
    }

    fun stopAppsOnLeave(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STOP_APPS_ON_LEAVE, false)

    fun setStopAppsOnLeave(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STOP_APPS_ON_LEAVE, enabled).apply()
    }

    fun exitOverlayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EXIT_OVERLAY_ENABLED, true)

    fun setExitOverlayEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXIT_OVERLAY_ENABLED, enabled).apply()
    }

    fun exitOverlayX(context: Context): Int =
        prefs(context).getInt(KEY_EXIT_OVERLAY_X, Int.MIN_VALUE)

    fun exitOverlayY(context: Context): Int =
        prefs(context).getInt(KEY_EXIT_OVERLAY_Y, Int.MIN_VALUE)

    fun setExitOverlayPosition(context: Context, x: Int, y: Int) {
        prefs(context).edit()
            .putInt(KEY_EXIT_OVERLAY_X, x)
            .putInt(KEY_EXIT_OVERLAY_Y, y)
            .apply()
    }

    fun resetExitOverlayPosition(context: Context) {
        prefs(context).edit()
            .putInt(KEY_EXIT_OVERLAY_X, Int.MIN_VALUE)
            .putInt(KEY_EXIT_OVERLAY_Y, Int.MIN_VALUE)
            .apply()
    }

    fun hideRoot(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_ROOT, false)

    fun setHideRoot(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_ROOT, enabled).apply()
    }

    fun disableFlagSecure(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DISABLE_FLAG_SECURE, false)

    fun setDisableFlagSecure(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DISABLE_FLAG_SECURE, enabled).apply()
    }

    fun requestInstallPackage(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REQUEST_INSTALL_PACKAGE, false)

    fun setRequestInstallPackage(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REQUEST_INSTALL_PACKAGE, enabled).apply()
    }

    fun hostSigningFallback(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HOST_SIGNING_FALLBACK, false)

    fun setHostSigningFallback(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOST_SIGNING_FALLBACK, enabled).apply()
    }

    fun installDefaultApks(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INSTALL_DEFAULT_APKS, true)

    fun setInstallDefaultApks(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_INSTALL_DEFAULT_APKS, enabled).apply()
    }

    fun profileJson(context: Context, packageName: String, userId: Int): String {
        val key = "$KEY_PROFILE${packageName}_$userId"
        return prefs(context).getString(key, "{}") ?: "{}"
    }

    fun setProfileJson(context: Context, packageName: String, userId: Int, json: String) {
        val key = "$KEY_PROFILE${packageName}_$userId"
        prefs(context).edit().putString(key, json).apply()
    }

    fun perAppHideRoot(context: Context, packageName: String, userId: Int): Boolean {
        val key = "$KEY_PER_APP hide_root"
        return prefs(context).getBoolean("$key${packageName}_$userId", false)
    }

    fun setPerAppHideRoot(context: Context, packageName: String, userId: Int, enabled: Boolean) {
        val key = "$KEY_PER_APP hide_root"
        prefs(context).edit().putBoolean("$key${packageName}_$userId", enabled).apply()
    }

    fun perAppDisableFlagSecure(context: Context, packageName: String, userId: Int): Boolean {
        val key = "$KEY_PER_APP disable_flag_secure"
        return prefs(context).getBoolean("$key${packageName}_$userId", false)
    }

    fun setPerAppDisableFlagSecure(context: Context, packageName: String, userId: Int, enabled: Boolean) {
        val key = "$KEY_PER_APP disable_flag_secure"
        prefs(context).edit().putBoolean("$key${packageName}_$userId", enabled).apply()
    }

    fun perAppRequestInstallPackage(context: Context, packageName: String, userId: Int): Boolean {
        val key = "$KEY_PER_APP request_install_package"
        return prefs(context).getBoolean("$key${packageName}_$userId", false)
    }

    fun setPerAppRequestInstallPackage(context: Context, packageName: String, userId: Int, enabled: Boolean) {
        val key = "$KEY_PER_APP request_install_package"
        prefs(context).edit().putBoolean("$key${packageName}_$userId", enabled).apply()
    }

    fun launchOptions(context: Context, packageName: String): String {
        val key = "$KEY_LAUNCH_OPTIONS$packageName"
        return prefs(context).getString(key, "{}") ?: "{}"
    }

    fun setLaunchOptions(context: Context, packageName: String, json: String) {
        val key = "$KEY_LAUNCH_OPTIONS$packageName"
        prefs(context).edit().putString(key, json).apply()
    }

    fun launchProfile(context: Context, packageName: String): String {
        val key = "$KEY_LAUNCH_PROFILE$packageName"
        return prefs(context).getString(key, "off") ?: "off"
    }

    fun setLaunchProfile(context: Context, packageName: String, mode: String) {
        val key = "$KEY_LAUNCH_PROFILE$packageName"
        prefs(context).edit().putString(key, mode).apply()
    }

    fun dataTools(context: Context, packageName: String): String {
        val key = "$KEY_DATA_TOOLS$packageName"
        return prefs(context).getString(key, "{}") ?: "{}"
    }

    fun setDataTools(context: Context, packageName: String, json: String) {
        val key = "$KEY_DATA_TOOLS$packageName"
        prefs(context).edit().putString(key, json).apply()
    }

    fun diagnostics(context: Context, packageName: String): String {
        val key = "$KEY_DIAGNOSTICS$packageName"
        return prefs(context).getString(key, "{}") ?: "{}"
    }

    fun setDiagnostics(context: Context, packageName: String, json: String) {
        val key = "$KEY_DIAGNOSTICS$packageName"
        prefs(context).edit().putString(key, json).apply()
    }

    fun userRemark(context: Context, userId: Int): String {
        val stored = prefs(context).getString("remark_$userId", null)
        return if (stored.isNullOrBlank()) "User $userId" else stored
    }

    fun setUserRemark(context: Context, userId: Int, remark: String) {
        prefs(context).edit().putString("remark_$userId", remark.takeIf { it.isNotBlank() }).apply()
    }
}

object SandboxStorageFolders {
    val ALL = BlackBoxCore.getAllPossibleSharedFolders()
    val KNOWN = BlackBoxCore.getKnownSharedFolders()
}

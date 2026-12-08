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
    private const val KEY_HIDE_XPOSED = "hide_xposed"
    private const val KEY_DISABLE_FLAG_SECURE = "disable_flag_secure"
    private const val KEY_REQUEST_INSTALL_PACKAGE = "request_install_package"
    private const val KEY_STORAGE_QUOTA_MB = "storage_quota_mb"
    private const val KEY_STORAGE_TIERING = "storage_tiering"
    private const val KEY_STORAGE_SD_CARD_FUSION = "storage_sd_card_fusion"
    private const val KEY_STORAGE_FOLDER_LIMITS = "storage_folder_limits"
    private const val KEY_STORAGE_ANALYTICS = "storage_analytics"
    private const val KEY_DNS_SERVERS = "dns_servers"
    private const val KEY_NETWORK_PROFILE = "network_profile"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaultSharedFolders(context: Context): Set<String> {
        val stored = prefs(context).getStringSet(KEY_DEFAULT_FOLDERS, emptySet()).orEmpty()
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

    fun hideRoot(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_ROOT, false)

    fun setHideRoot(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_ROOT, enabled).apply()
    }

    fun hideXposed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_XPOSED, false)

    fun setHideXposed(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_XPOSED, enabled).apply()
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

    fun storageQuotaMb(context: Context): Int =
        prefs(context).getInt(KEY_STORAGE_QUOTA_MB, 512).coerceIn(64, 8192)

    fun setStorageQuotaMb(context: Context, mb: Int) {
        prefs(context).edit().putInt(KEY_STORAGE_QUOTA_MB, mb.coerceIn(64, 8192)).apply()
    }

    fun storageTiering(context: Context): String {
        val stored = prefs(context).getString(KEY_STORAGE_TIERING, "hot,warm,cold") ?: "hot,warm,cold"
        return stored
    }

    fun setStorageTiering(context: Context, tiers: String) {
        prefs(context).edit().putString(KEY_STORAGE_TIERING, tiers).apply()
    }

    fun storageSdCardFusion(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STORAGE_SD_CARD_FUSION, true)

    fun setStorageSdCardFusion(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STORAGE_SD_CARD_FUSION, enabled).apply()
    }

    fun storageFolderLimits(context: Context): String {
        val stored = prefs(context).getString(KEY_STORAGE_FOLDER_LIMITS, "") ?: ""
        return stored
    }

    fun setStorageFolderLimits(context: Context, limits: String) {
        prefs(context).edit().putString(KEY_STORAGE_FOLDER_LIMITS, limits).apply()
    }

    fun storageAnalytics(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STORAGE_ANALYTICS, false)

    fun setStorageAnalytics(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STORAGE_ANALYTICS, enabled).apply()
    }

    fun dnsServers(context: Context): List<String> {
        val stored = prefs(context).getString(KEY_DNS_SERVERS, "8.8.8.8,8.8.4.4") ?: "8.8.8.8,8.8.4.4"
        return stored.split(",").map { it.trim() }.toList()
    }

    fun setDnsServers(context: Context, servers: List<String>) {
        prefs(context).edit().putString(KEY_DNS_SERVERS, servers.joinToString(",")).apply()
    }

    fun networkProfile(context: Context): String {
        val stored = prefs(context).getString(KEY_NETWORK_PROFILE, "default") ?: "default"
        return stored
    }

    fun setNetworkProfile(context: Context, profile: String) {
        prefs(context).edit().putString(KEY_NETWORK_PROFILE, profile).apply()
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
    val ALL = BlackBoxCore.getKnownSharedFolders()
}

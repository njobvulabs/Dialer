package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed class BingWallpaperResult {
    data class Success(val paths: List<String>, val credit: String?) : BingWallpaperResult()
    data class Error(val message: String) : BingWallpaperResult()
    data object WifiRequired : BingWallpaperResult()
}

object BingWallpapers {
    const val MAX_IMAGES = 8
    const val MIN_INTERVAL_MS = 12 * 60 * 60 * 1000L
    private const val API_URL = "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=en-US"
    private const val BASE_URL = "https://www.bing.com"
    private const val MAX_JSON_BYTES = 256 * 1024
    private const val MAX_IMAGE_BYTES = 4L * 1024 * 1024
    private const val TIMEOUT_MS = 10_000

    private const val PREFS = "app_settings"
    private const val KEY_LAST_FETCH = "last_bing_fetch"
    private const val KEY_CREDIT = "bing_wallpaper_credit"

    fun dir(context: Context): File = File(context.filesDir, "bing_wallpapers")

    fun cached(context: Context): List<String> {
        val files = dir(context).listFiles { f ->
            f.isFile && f.name.startsWith("bing_") && f.name.endsWith(".jpg") && f.length() > 0
        } ?: return emptyList()
        return files.sortedByDescending { it.name }.map { it.absolutePath }
    }

    fun credit(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CREDIT, null)?.takeIf { it.isNotBlank() }

    fun lastFetch(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_FETCH, 0L)

    fun clear(context: Context) {
        runCatching { dir(context).deleteRecursively() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_LAST_FETCH)
            .remove(KEY_CREDIT)
            .apply()
    }

    fun prune(context: Context, keep: Set<String>) {
        val keepNames = keep.mapTo(HashSet()) { File(it).name }
        dir(context).listFiles()?.forEach { file ->
            if (file.name !in keepNames) runCatching { file.delete() }
        }
    }

    fun isUnmetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    suspend fun fetch(context: Context, wifiOnly: Boolean, force: Boolean): BingWallpaperResult =
        withContext(Dispatchers.IO) {
            if (wifiOnly && !isUnmetered(context)) return@withContext BingWallpaperResult.WifiRequired
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = prefs.getLong(KEY_LAST_FETCH, 0L)
            val now = System.currentTimeMillis()
            if (!force && now - last < MIN_INTERVAL_MS && cached(context).isNotEmpty()) {
                return@withContext BingWallpaperResult.Success(cached(context), credit(context))
            }
            runCatching {
                val json = fetchJson()
                val images = json.optJSONArray("images")
                    ?: throw IOException("Missing images in Bing response")
                val outDir = dir(context)
                if (!outDir.exists() && !outDir.mkdirs()) throw IOException("Cannot create wallpaper dir")
                val paths = ArrayList<String>(MAX_IMAGES)
                var firstCredit: String? = null
                val count = minOf(images.length(), MAX_IMAGES)
                for (i in 0 until count) {
                    val item = images.optJSONObject(i) ?: continue
                    val date = item.optString("startdate").filter { it.isDigit() }.take(8)
                    val rel = item.optString("url")
                    if (date.length != 8 || rel.isBlank()) continue
                    val caption = item.optString("copyright")
                    if (firstCredit == null && caption.isNotBlank()) firstCredit = caption
                    val target = File(outDir, "bing_$date.jpg")
                    if (!target.exists() || target.length() == 0L) {
                        downloadImage(absoluteUrl(rel), target)
                    }
                    paths.add(target.absolutePath)
                }
                if (paths.isEmpty()) throw IOException("No usable Bing images")
                prune(context, paths.toSet())
                prefs.edit()
                    .putLong(KEY_LAST_FETCH, now)
                    .putString(KEY_CREDIT, firstCredit)
                    .apply()
                BingWallpaperResult.Success(paths, firstCredit)
            }.getOrElse { e ->
                val existing = cached(context)
                if (existing.isNotEmpty() && !force) {
                    BingWallpaperResult.Success(existing, credit(context))
                } else {
                    BingWallpaperResult.Error(e.message ?: "Bing fetch failed")
                }
            }
        }

    private fun absoluteUrl(rel: String): String =
        if (rel.startsWith("http://") || rel.startsWith("https://")) rel else BASE_URL + rel

    private fun fetchJson(): JSONObject {
        val conn = URL(API_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.setRequestProperty("User-Agent", "NJDialer/1.1")
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Bing HTTP ${conn.responseCode}")
            }
            val bytes = conn.inputStream.use { readBounded(it, MAX_JSON_BYTES) }
            JSONObject(String(bytes, Charsets.UTF_8))
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadImage(url: String, target: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.setRequestProperty("User-Agent", "NJDialer/1.1")
        val tmp = File(target.parentFile, ".tmp_${target.name}")
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Bing image HTTP ${conn.responseCode}")
            }
            val type = conn.contentType.orEmpty()
            if (type.isNotBlank() && !type.startsWith("image/")) {
                throw IOException("Unexpected content type: $type")
            }
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(8 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_IMAGE_BYTES) throw IOException("Bing image too large")
                        out.write(buffer, 0, n)
                    }
                }
            }
            if (tmp.length() < 1024L) throw IOException("Bing image too small")
            if (!tmp.renameTo(target)) {
                if (target.exists()) {
                    tmp.delete()
                } else {
                    throw IOException("Cannot store Bing image")
                }
            }
        } finally {
            runCatching { tmp.delete() }
            conn.disconnect()
        }
    }

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("Bing response too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}

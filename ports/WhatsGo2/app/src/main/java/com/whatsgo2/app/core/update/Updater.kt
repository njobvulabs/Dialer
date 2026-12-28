package com.whatsgo2.app.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String = ""
)

object Updater {
    private const val RELEASES_URL =
        "https://api.github.com/repos/adithyanlabs/WhatsGo2/releases?per_page=10"

    private val http = OkHttpClient()

    fun currentVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** Stargazers of the repository, or null when GitHub can't be reached or refuses. */
    suspend fun fetchStarCount(repoApiUrl: String): Int? =
        fetchGitHubJson(repoApiUrl)?.optInt("stargazers_count", -1)?.takeIf { it >= 0 }

    /** The bio on a GitHub profile, or null when there is none or GitHub can't be reached. */
    suspend fun fetchBio(login: String): String? =
        fetchGitHubJson("https://api.github.com/users/$login")
            ?.takeUnless { it.isNull("bio") }?.optString("bio")?.trim()?.takeIf { it.isNotEmpty() }

    private suspend fun fetchGitHubJson(url: String): JSONObject? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .build()
        try {
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) JSONObject(resp.body?.string().orEmpty()) else null
            }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    /** Returns the newest release if it is newer than the installed version, else null. Throws on network errors. */
    suspend fun fetchLatest(context: Context, includeNightly: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("GitHub returned ${resp.code}")
            val releases = JSONArray(resp.body?.string() ?: "[]")
            for (i in 0 until releases.length()) {
                val r = releases.getJSONObject(i)
                if (r.optBoolean("draft")) continue
                val tag = r.optString("tag_name")
                val isNightlyTag = tag.equals("nightly", ignoreCase = true)

                // Nightly is an opt-in channel; alpha and beta releases stay available.
                if (isNightlyTag && !includeNightly) continue

                val version = if (isNightlyTag) {
                    nightlyVersion(r.optString("body")) ?: continue
                } else {
                    tag
                }

                val assets = r.optJSONArray("assets") ?: continue
                var apk: org.json.JSONObject? = null
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    if (isApkFor(a.optString("name"), Build.SUPPORTED_ABIS)) { apk = a; break }
                }
                if (apk == null) continue
                if (compareVersions(version, currentVersion(context)) <= 0) continue
                val apkName = apk.getString("name")
                val sums = (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "SHA256SUMS" }
                    ?: throw IOException("Release $version has no SHA256SUMS")
                val checksum = fetchChecksum(sums.getString("browser_download_url"), apkName)
                val info = UpdateInfo(
                    version = version,
                    notes = cleanNotes(r.optString("body")),
                    apkUrl = apk.getString("browser_download_url"),
                    sizeBytes = apk.optLong("size", 0L),
                    sha256 = checksum
                )
                return@withContext info
            }
            null
        }
    }

    internal fun isApkFor(name: String, abis: Array<String>): Boolean =
        name.endsWith(".apk", ignoreCase = true) &&
            name.endsWith("_armv7.apk", ignoreCase = true) == ("arm64-v8a" !in abis)

    private fun fetchChecksum(url: String, apkName: String): String {
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Checksum HTTP ${response.code}")
            return checksumFor(response.body?.string() ?: throw IOException("Empty checksum response"), apkName)
        }
    }

    internal fun checksumFor(contents: String, apkName: String): String =
        contents.lineSequence().mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[1].removePrefix("*") == apkName && parts[0].matches(Regex("[0-9a-fA-F]{64}"))) {
                    parts[0].lowercase()
                } else null
            }.firstOrNull() ?: throw IOException("No checksum for $apkName")

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            if (info.sizeBytes <= 0 || !info.sha256.matches(Regex("[0-9a-fA-F]{64}"))) {
                throw IOException("Update has no valid size or checksum")
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "WhatsGo2-update.apk")

            dir.listFiles()?.forEach { it.delete() }
            val tmp = File(dir, out.name + ".part")
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                var read = 0L
                http.newCall(Request.Builder().url(info.apkUrl).build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IOException("Empty response")
                    if (body.contentLength() > 0 && body.contentLength() != info.sizeBytes) throw IOException("Update size mismatch")
                    body.byteStream().use { input ->
                        tmp.outputStream().use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                ensureActive()
                                read += n
                                if (read > info.sizeBytes) throw IOException("Update exceeds advertised size")
                                digest.update(buf, 0, n)
                                output.write(buf, 0, n)
                                onProgress((read.toFloat() / info.sizeBytes).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (read != info.sizeBytes) throw IOException("Update size mismatch")
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                if (!actual.equals(info.sha256, ignoreCase = true)) throw IOException("Update checksum mismatch")
                if (!tmp.renameTo(out)) throw IOException("Couldn't save the update file")
                out
            } finally {
                tmp.delete()
            }
        }

    /** Opens the system installer. Returns false if the user must first allow installs from this app. */
    fun install(context: Context, apk: File): Boolean {
        if (!isTrustedApk(context, apk)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }

    private fun isTrustedApk(context: Context, apk: File): Boolean = runCatching {
        val file = apk.canonicalFile
        val updatesDir = File(context.cacheDir, "updates").canonicalFile
        if (file.parentFile != updatesDir || !file.isFile || file.extension.lowercase() != "apk") return false
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        @Suppress("DEPRECATION")
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
        if (archive.packageName != context.packageName) return false
        @Suppress("DEPRECATION")
        val installed = pm.getPackageInfo(context.packageName, flags)
        val installedSigners = signerDigests(installed)
        installedSigners.isNotEmpty() && installedSigners == signerDigests(archive)
    }.getOrDefault(false)

    private fun signerDigests(info: PackageInfo): Set<String> {
        @Suppress("DEPRECATION")
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else info.signatures
        return signatures.orEmpty().mapTo(HashSet()) { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
    }

    private data class ParsedVersion(
        val numbers: List<BigInteger>,
        val prerelease: List<String>?
    )

    private fun nightlyVersion(notes: String): String? =
        Regex("(?m)^Nightly version:\\s*(\\S+)\\s*$")
            .find(notes)?.groupValues?.get(1)

    internal fun compareVersions(left: String, right: String): Int {
        val a = parseVersion(left) ?: return 0
        val b = parseVersion(right) ?: return 0

        for (i in 0 until maxOf(a.numbers.size, b.numbers.size)) {
            val order = a.numbers.getOrElse(i) { BigInteger.ZERO }
                .compareTo(b.numbers.getOrElse(i) { BigInteger.ZERO })
            if (order != 0) return order
        }

        if (a.prerelease == null) return if (b.prerelease == null) 0 else 1
        if (b.prerelease == null) return -1
        for (i in 0 until maxOf(a.prerelease.size, b.prerelease.size)) {
            val x = a.prerelease.getOrNull(i) ?: return -1
            val y = b.prerelease.getOrNull(i) ?: return 1
            val xNumber = x.toBigIntegerOrNull()
            val yNumber = y.toBigIntegerOrNull()
            val order = when {
                xNumber != null && yNumber != null -> xNumber.compareTo(yNumber)
                xNumber != null -> -1
                yNumber != null -> 1
                else -> x.compareTo(y, ignoreCase = true)
            }
            if (order != 0) return order
        }
        return 0
    }

    private fun parseVersion(version: String): ParsedVersion? {
        val match = Regex("^v?(\\d+(?:\\.\\d+)*)(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?$")
            .matchEntire(version.trim()) ?: return null
        val numbers = match.groupValues[1].split('.').map { it.toBigIntegerOrNull() ?: return null }
        val prerelease = match.groupValues[2].takeIf { it.isNotEmpty() }?.split('.')
        return ParsedVersion(numbers, prerelease)
    }

    private fun cleanNotes(md: String): String =
        md.lines().joinToString("\n") { l ->
            l.trim()
                .replace(Regex("^#{1,6}\\s*"), "")
                .replace(Regex("^[-*]\\s+"), "• ")
                .replace("**", "")
                .replace("`", "")
        }.trim().ifBlank { "No release notes provided." }
}

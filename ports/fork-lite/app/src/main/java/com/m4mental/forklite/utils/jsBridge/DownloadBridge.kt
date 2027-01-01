package com.m4mental.forklite.utils.jsBridge

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.widget.Toast
import com.m4mental.forklite.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class DownloadBridge(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun downloadBase64File(base64Data: String, mimeType: String) {
        Thread {
            runCatching {
                if (!base64Data.contains(",")) {
                    postToast(context.getString(R.string.download_failed_invalid_data))
                    return@Thread
                }

                val data = Base64.decode(base64Data.substringAfter(","), Base64.DEFAULT)
                val isImage = mimeType.startsWith("image/")
                val isVideo = mimeType.startsWith("video/")
                val (finalData, finalMimeType, extension) = when {
                    isImage -> {
                        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
                        if (bitmap != null) {
                            val outputStream = ByteArrayOutputStream()
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                            Triple(outputStream.toByteArray(), "image/png", "png")
                        } else {
                            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                            Triple(data, mimeType, ext)
                        }
                    }
                    isVideo -> {
                        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "mp4"
                        Triple(data, mimeType, ext)
                    }
                    else -> {
                        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                        Triple(data, mimeType, ext)
                    }
                }
                saveBytes(finalData, finalMimeType, extension)
            }.onFailure {
                postToast(context.getString(R.string.failed_to_save_file))
            }
        }.start()
    }

    @JavascriptInterface
    fun downloadUrl(url: String, mimeType: String = "", userAgent: String = "") {
        val safeUrl = url.trim()
        if (safeUrl.isEmpty()) {
            postToast(context.getString(R.string.failed_to_save_file))
            return
        }
        if (safeUrl.startsWith("data:", ignoreCase = true)) {
            downloadBase64File(safeUrl, mimeType.ifBlank { guessMimeFromDataUrl(safeUrl) })
            return
        }
        if (safeUrl.startsWith("blob:", ignoreCase = true)) {
            postToast(context.getString(R.string.failed_to_save_file))
            return
        }
        Thread {
            runCatching {
                downloadHttpUrl(safeUrl, mimeType, userAgent)
            }.onFailure {
                postToast(context.getString(R.string.failed_to_save_file))
            }
        }.start()
    }

    private fun downloadHttpUrl(url: String, mimeTypeHint: String, userAgent: String) {
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("Accept", "*/*")
            if (!userAgent.isNullOrBlank()) setRequestProperty("User-Agent", userAgent)
            if (!cookie.isNullOrBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            val resolvedMime = mimeTypeHint.ifBlank {
                connection.contentType?.substringBefore(';')?.trim().orEmpty()
            }.ifBlank { guessMimeFromUrl(url) }
            val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
                ?: extensionFromUrl(url)
                ?: if (resolvedMime.startsWith("video/")) "mp4" else "bin"
            val fileName = "${System.currentTimeMillis()}.$extension"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, resolvedMime.ifBlank { "application/octet-stream" })
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ForkLite")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        connection.inputStream.use { input -> input.copyTo(out) }
                    } ?: error("stream failed")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ForkLite")
                dir.mkdirs()
                FileOutputStream(File(dir, fileName)).use { out ->
                    connection.inputStream.use { input -> input.copyTo(out) }
                }
            }
            postToast(context.getString(R.string.saved_to_downloads))
        } finally {
            connection.disconnect()
        }
    }

    private fun saveBytes(data: ByteArray, mimeType: String, extension: String) {
        val fileName = "${System.currentTimeMillis()}.$extension"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ForkLite")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let {
                resolver.openOutputStream(it)?.use { outputStream -> outputStream.write(data) }
                contentValues.clear()
                contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                postToast(context.getString(R.string.saved_to_downloads))
            } ?: postToast(context.getString(R.string.failed_to_save_file))
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ForkLite")
            dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { it.write(data) }
            postToast(context.getString(R.string.saved_to_downloads))
        }
    }

    private fun guessMimeFromDataUrl(dataUrl: String): String {
        return dataUrl.substringAfter("data:").substringBefore(";").substringBefore(",").ifBlank { "application/octet-stream" }
    }

    private fun guessMimeFromUrl(url: String): String {
        val ext = extensionFromUrl(url) ?: return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "application/octet-stream"
    }

    private fun extensionFromUrl(url: String): String? {
        val path = runCatching { Uri.parse(url).path }.getOrNull() ?: return null
        val ext = path.substringAfterLast('.', "")
        return ext.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
    }

    private fun postToast(message: String) {
        mainHandler.post { Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show() }
    }
}
package com.whatsgo2.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** What a web page says about itself. [image] is an absolute address, still to be downloaded. */
data class PageInfo(val title: String, val description: String, val image: String?)

class FetchedPreview(val title: String, val description: String, val thumbnail: ByteArray?)

/**
 * Reads the title, description and picture of a web page, for a link being typed. Only public
 * https addresses are visited, and downloads are limited in size and time.
 */
object LinkPreviewFetcher {
    private const val MAX_PAGE_BYTES = 512 * 1024
    private const val MAX_IMAGE_BYTES = 3 * 1024 * 1024
    private const val MAX_REDIRECTS = 5
    private const val TIMEOUT_MS = 6_000
    private const val THUMBNAIL_PX = 240
    private const val USER_AGENT = "Mozilla/5.0 (compatible; LinkPreview/1.0)"

    /** Null when the page can't be read or has no title. */
    suspend fun fetch(url: String): FetchedPreview? = withContext(Dispatchers.IO) {
        runCatching {
            val secure = if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
            val page = download(URL(secure), "text/html", MAX_PAGE_BYTES, truncate = true) ?: return@runCatching null
            val charset = page.contentType.substringAfter("charset=", "").substringBefore(';').trim(' ', '"')
            val html = String(page.bytes, runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8))
            val info = parsePage(html, page.url) ?: return@runCatching null
            val thumbnail = info.image?.let { runCatching { thumbnail(URL(it)) }.getOrNull() }
            FetchedPreview(info.title, info.description, thumbnail)
        }.getOrNull()
    }

    private class Download(val url: URL, val contentType: String, val bytes: ByteArray)

    private fun download(start: URL, type: String, limit: Int, truncate: Boolean): Download? {
        var url = start
        repeat(MAX_REDIRECTS + 1) {
            if (url.protocol != "https" || !isPublicHost(url.host)) return null
            val connection = url.openConnection() as HttpURLConnection
            try {
                // followed by hand, so every address on the way is checked
                connection.instanceFollowRedirects = false
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.setRequestProperty("Accept", type)
                val code = connection.responseCode
                if (code in 300..399) {
                    url = URL(url, connection.getHeaderField("Location") ?: return null)
                    return@repeat
                }
                val contentType = connection.contentType.orEmpty().lowercase()
                if (code != 200 || !contentType.startsWith(type.substringBefore('*'))) return null
                val deadline = System.nanoTime() + TIMEOUT_MS * 1_000_000L
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                connection.inputStream.use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (out.size() + read > limit) {
                            if (!truncate) return null
                            out.write(buffer, 0, limit - out.size())
                            break
                        }
                        out.write(buffer, 0, read)
                        if (System.nanoTime() > deadline) return null
                    }
                }
                return Download(url, contentType, out.toByteArray())
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    /** False for this phone and the local network, which a preview has no business reading. */
    private fun isPublicHost(host: String): Boolean = InetAddress.getAllByName(host).all { isPublicAddress(it) }

    internal fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val bytes = address.address
        val first = bytes[0].toInt() and 0xff
        // IPv6 unique local (fc00::/7) and carrier-grade NAT (100.64.0.0/10)
        return if (address is Inet6Address) first and 0xfe != 0xfc
        else !(first == 100 && (bytes[1].toInt() and 0xc0) == 64)
    }

    private fun thumbnail(url: URL): ByteArray? {
        val image = download(url, "image/*", MAX_IMAGE_BYTES, truncate = false)?.bytes ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMBNAIL_PX) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            image, 0, image.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val scale = THUMBNAIL_PX.toFloat() / max(decoded.width, decoded.height)
        val scaled = if (scale >= 1f) decoded else Bitmap.createScaledBitmap(
            decoded, max(1, (decoded.width * scale).roundToInt()), max(1, (decoded.height * scale).roundToInt()), true
        )
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
        return out.toByteArray()
    }
}

private val MetaTag = Regex("""<meta\b(?:[^'">]++|"[^"]*+"|'[^']*+')*+>""", RegexOption.IGNORE_CASE)
private val Attribute = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val TitleTag = Regex("""<title\b[^>]*>([^<]*)</title>""", RegexOption.IGNORE_CASE)
private val Entity = Regex("""&(#[xX][0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos|nbsp);""")
private val Whitespace = Regex("""\s+""")
private const val MAX_TEXT = 300

/** The Open Graph details of [html], falling back to the plain page tags. Null without a title. */
internal fun parsePage(html: String, base: URL): PageInfo? {
    val meta = HashMap<String, String>()
    for (tag in MetaTag.findAll(html)) {
        val attributes = Attribute.findAll(tag.value).associate { match ->
            match.groupValues[1].lowercase() to match.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
        }
        val name = (attributes["property"] ?: attributes["name"])?.lowercase() ?: continue
        val content = attributes["content"]?.takeIf { it.isNotBlank() } ?: continue
        meta.getOrPut(name) { content }
    }
    fun first(vararg names: String) = names.firstNotNullOfOrNull { meta[it] }

    val title = clean(first("og:title", "twitter:title") ?: TitleTag.find(html)?.groupValues?.get(1).orEmpty())
    if (title.isEmpty()) return null
    val description = clean(first("og:description", "twitter:description", "description").orEmpty())
    val image = first("og:image", "og:image:url", "twitter:image")
        ?.let { runCatching { URL(base, decodeEntities(it.trim())).toString() }.getOrNull() }
    return PageInfo(title, description, image)
}

private fun clean(text: String) = decodeEntities(text).replace(Whitespace, " ").trim().take(MAX_TEXT)

private fun decodeEntities(text: String): String = Entity.replace(text) { match ->
    val name = match.groupValues[1]
    when (name) {
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "quot" -> "\""
        "apos" -> "'"
        "nbsp" -> " "
        else -> {
            val code = if (name[1] == 'x' || name[1] == 'X') name.drop(2).toIntOrNull(16)
            else name.drop(1).toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else match.value
        }
    }
}

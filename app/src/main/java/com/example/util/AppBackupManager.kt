package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.data.db.AppDatabase
import com.example.data.db.BlockedNumberEntity
import com.example.data.db.ContactEntity
import com.example.data.db.CalendarEventEntity
import com.example.data.db.NoteEntity
import com.example.data.repository.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object AppBackupManager {

    private const val VERSION = 1
    private const val BUNDLE_VERSION = 2
    private const val BUNDLE_FORMAT = "nj-dialer-backup"
    private const val MAX_ZIP_ENTRIES = 128
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
    private const val MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024

    private val PREF_KEYS_BOOLEAN = listOf(
        "vibrate_on_connect", "flash_on_call", "block_unknown_callers",
        "block_private_callers", "block_international", "silent_first_time",
        "announce_caller", "auto_record_calls", "missed_reminder_enabled"
    )
    private val PREF_KEYS_STRING = listOf(
        "theme_mode", "accent", "missed_reminder_interval", "local_country_code"
    )
    private val LAUNCHER_PREF_KEYS = listOf(
        "launcher_wallpaper",
        "launcher_wallpaper_mode",
        "launcher_wallpaper_paths",
        "launcher_slideshow_interval",
        "launcher_slideshow_shuffle",
        "launcher_bg_opacity",
        "launcher_scrim",
        "launcher_wallpaper_scale"
    )

    fun backupFile(): File {
        val dir = File(
            android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS
            ), "NJ-Dialer"
        )
        dir.mkdirs()
        return File(dir, "nj_backup_${System.currentTimeMillis()}.json")
    }

    suspend fun export(context: Context, repository: AppRepository): File? =
        withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(context)
                val json = buildJson(context, db, repository)
                val out = backupFile()
                out.writeText(json.toString(2))
                out
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }

    suspend fun exportTo(
        context: Context,
        repository: AppRepository,
        output: OutputStream
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            ZipOutputStream(output.buffered()).use { zip ->
                writeBundle(context, repository, zip)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private suspend fun buildJson(
        context: Context,
        db: AppDatabase,
        repository: AppRepository
    ): JSONObject {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("exported_at", System.currentTimeMillis())

        root.put("notes", JSONArray().apply {
            db.noteDao().getAllNotesOnce().forEach { n ->
                put(JSONObject()
                    .put("title", n.title)
                    .put("content", n.content)
                    .put("colorHex", n.colorHex)
                    .put("isPinned", n.isPinned)
                    .put("category", n.category)
                    .put("isPrivate", n.isPrivate)
                    .put("isTodo", n.isTodo)
                    .put("done", n.done)
                    .put("timestamp", n.timestamp))
            }
        })

        root.put("todos", JSONArray().apply {
            db.noteDao().getAllNotesOnce().filter { it.isTodo }.forEach { n ->
                put(JSONObject()
                    .put("id", "note_${n.id}")
                    .put("text", n.title)
                    .put("done", n.done)
                    .put("ts", n.timestamp))
            }
        })

        root.put("bookmarks", JSONArray().apply {
            db.bookmarkDao().getAllBookmarksOnce().forEach { b ->
                put(JSONObject().put("title", b.title).put("url", b.url)
                    .put("createdAt", b.createdAt))
            }
        })

        root.put("browser_history", JSONArray().apply {
            db.historyDao().getAllHistoryOnce().forEach { h ->
                put(JSONObject().put("title", h.title).put("url", h.url)
                    .put("timestamp", h.timestamp))
            }
        })

        root.put("speed_dials", JSONArray().apply {
            db.speedDialDao().getAllSpeedDialsOnce().forEach { s ->
                put(JSONObject().put("digit", s.digit).put("phoneNumber", s.phoneNumber)
                    .put("label", s.label))
            }
        })

        root.put("blocked_numbers", JSONArray().apply {
            db.blockedNumberDao().getBlockedOnce().forEach { b ->
                put(JSONObject().put("number", b.number).put("reason", b.reason)
                    .put("timestamp", b.timestamp))
            }
        })

        root.put("contacts", JSONArray().apply {
            db.contactDao().getAllContactsOnce().forEach { c ->
                put(JSONObject()
                    .put("name", c.name)
                    .put("phoneNumber", c.phoneNumber)
                    .put("email", c.email)
                    .put("isFavorite", c.isFavorite)
                    .put("groupName", c.groupName)
                    .put("isPrivate", c.isPrivate)
                    .put("avatarUri", c.avatarUri)
                    .put("company", c.company)
                    .put("address", c.address)
                    .put("birthday", c.birthday)
                    .put("notes", c.notes))
            }
        })

        root.put("calendar_events", JSONArray().apply {
            repository.allCalendarEvents().forEach { event ->
                put(JSONObject().put("title", event.title).put("details", event.details)
                    .put("startAt", event.startAt).put("endAt", event.endAt)
                    .put("createdAt", event.createdAt))
            }
        })

        val prefsJson = JSONObject()
        val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        PREF_KEYS_BOOLEAN.forEach { prefsJson.put(it, prefs.getBoolean(it, false)) }
        PREF_KEYS_STRING.forEach { prefsJson.put(it, prefs.getString(it, "") ?: "") }
        root.put("prefs", prefsJson)

        return root
    }

    private suspend fun writeBundle(
        context: Context,
        repository: AppRepository,
        zip: ZipOutputStream
    ) {
        val appPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val timestamp = System.currentTimeMillis()
        val manifest = JSONObject()
            .put("format", BUNDLE_FORMAT)
            .put("version", BUNDLE_VERSION)
            .put("timestamp", timestamp)

        val snapshots = JSONObject()
        snapshots.put("app_settings", snapshotPrefs(appPrefs))
        snapshots.put("launcher", snapshotPrefs(appPrefs, LAUNCHER_PREF_KEYS))
        snapshots.put("assistant", snapshotPrefs(AssistantPrefs.get(context)))
        manifest.put("prefs", snapshots)

        val wallpapers = JSONObject()
        val staticEntry = "wallpapers/launcher_bg"
        val staticFile = File(context.filesDir, "launcher_bg")
        val wallpaperFiles = linkedMapOf<String, File>()
        if (staticFile.isFile) {
            wallpaperFiles[staticEntry] = staticFile
            wallpapers.put(
                "static",
                JSONObject().put("entry", staticEntry).put("name", "launcher_bg")
            )
        }

        val slideshowDir = LauncherWallpapers.dir(context)
        val slideshow = JSONArray()
        val referenced = linkedSetOf<String>()
        val storedPaths = runCatching {
            JSONArray(appPrefs.getString("launcher_wallpaper_paths", null) ?: "[]")
        }.getOrDefault(JSONArray())
        for (i in 0 until storedPaths.length()) {
            val path = storedPaths.optString(i)
            if (path.isBlank()) continue
            runCatching {
                val file = File(path)
                file.isFile && file.canonicalFile.parentFile?.canonicalPath == slideshowDir.canonicalPath
            }.getOrDefault(false).takeIf { it } ?: continue
            val file = File(path)
            if (wallpaperFiles.size < MAX_ZIP_ENTRIES - 2 && referenced.add(file.canonicalPath)) {
                val entry = "wallpapers/slideshow/${file.name}"
                wallpaperFiles[entry] = file
                slideshow.put(JSONObject().put("entry", entry).put("name", file.name))
            }
        }
        slideshowDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                if (wallpaperFiles.size >= MAX_ZIP_ENTRIES - 2) return@forEach
                if (!referenced.add(file.canonicalPath)) return@forEach
                val entry = "wallpapers/slideshow/${file.name}"
                wallpaperFiles[entry] = file
                slideshow.put(JSONObject().put("entry", entry).put("name", file.name))
            }
        wallpapers.put("slideshow", slideshow)
        manifest.put("wallpapers", wallpapers)

        writeZipEntry(zip, "manifest.json", manifest.toString(2).toByteArray(Charsets.UTF_8))
        val db = AppDatabase.getDatabase(context)
        writeZipEntry(zip, "data.json", buildJson(context, db, repository).toString(2).toByteArray(Charsets.UTF_8))
        wallpaperFiles.forEach { (entry, file) ->
            zip.putNextEntry(ZipEntry(entry))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun snapshotPrefs(
        prefs: SharedPreferences,
        keys: Collection<String>? = null
    ): JSONObject {
        val out = JSONObject()
        val selected = keys ?: prefs.all.keys.toList()
        selected.forEach { key ->
            val value = if (prefs.contains(key)) prefs.all[key] else null
            putTypedPref(out, key, value)
        }
        return out
    }

    private fun putTypedPref(out: JSONObject, key: String, value: Any?) {
        val entry = JSONObject()
        when (value) {
            null -> entry.put("type", "null")
            is Boolean -> entry.put("type", "boolean").put("value", value)
            is Int -> entry.put("type", "int").put("value", value)
            is Long -> entry.put("type", "long").put("value", value)
            is Float -> entry.put("type", "float").put("value", value.toDouble())
            is String -> entry.put("type", "string").put("value", value)
            is Set<*> -> entry.put("type", "string_set")
                .put("value", JSONArray(value.map { it.toString() }))
            else -> entry.put("type", "null")
        }
        out.put(key, entry)
    }

    private fun applyTypedPrefs(prefs: SharedPreferences, snapshot: JSONObject) {
        val editor = prefs.edit()
        val keys = snapshot.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = snapshot.optJSONObject(key) ?: continue
            when (entry.optString("type", "null")) {
                "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
                "int" -> editor.putInt(key, entry.optInt("value"))
                "long" -> editor.putLong(key, entry.optLong("value"))
                "float" -> editor.putFloat(key, entry.optDouble("value", 0.0).toFloat())
                "string" -> editor.putString(key, entry.optString("value"))
                "string_set" -> {
                    val values = entry.optJSONArray("value") ?: JSONArray()
                    val set = linkedSetOf<String>()
                    for (i in 0 until values.length()) set.add(values.optString(i))
                    editor.putStringSet(key, set)
                }
                else -> editor.remove(key)
            }
        }
        editor.apply()
    }

    data class ImportResult(
        val notes: Int,
        val todos: Boolean,
        val bookmarks: Int,
        val history: Int,
        val contacts: Int,
        val calendarEvents: Int
    )

    suspend fun import(
        context: Context,
        file: File,
        repository: AppRepository
    ): ImportResult? = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(file.readText())
            importRoot(context, root, repository)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun importAny(
        context: Context,
        file: File,
        repository: AppRepository
    ): ImportResult? = withContext(Dispatchers.IO) {
        try {
            val header = ByteArray(4)
            var read = 0
            file.inputStream().use { input ->
                while (read < header.size) {
                    val count = input.read(header, read, header.size - read)
                    if (count < 0) break
                    read += count
                }
            }
            if (read >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
                importZip(context, file, repository)
            } else {
                import(context, file, repository)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private suspend fun importZip(
        context: Context,
        file: File,
        repository: AppRepository
    ): ImportResult? = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "backup_restore_${System.currentTimeMillis()}")
        try {
            tempDir.mkdirs()
            val bundle = readBundle(file, tempDir)
            val result = importRoot(context, bundle.data, repository) ?: return@withContext null
            runCatching { applyManifest(context, bundle.manifest, bundle.wallpapers) }
            result
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun readBundle(file: File, tempDir: File): BundleData {
        val seen = mutableSetOf<String>()
        val wallpaperFiles = mutableMapOf<String, File>()
        var manifest: JSONObject? = null
        var data: JSONObject? = null
        var total = 0L

        ZipInputStream(file.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (!validEntryName(name) || !seen.add(name)) {
                    throw IOException("Invalid backup entry: $name")
                }
                if (seen.size > MAX_ZIP_ENTRIES) {
                    throw IOException("Too many backup entries")
                }
                when (name) {
                    "manifest.json" -> {
                        val bytes = ByteArrayOutputStream()
                        total = copyLimited(zip, bytes, total)
                        manifest = JSONObject(bytes.toString(Charsets.UTF_8.name()))
                    }
                    "data.json" -> {
                        val bytes = ByteArrayOutputStream()
                        total = copyLimited(zip, bytes, total)
                        data = JSONObject(bytes.toString(Charsets.UTF_8.name()))
                    }
                    else -> {
                        if (name.startsWith("wallpapers/")) {
                            val extracted = File(tempDir, "wallpaper_${seen.size}")
                            extracted.outputStream().use { out -> total = copyLimited(zip, out, total) }
                            wallpaperFiles[name] = extracted
                        } else {
                            total = copyLimited(zip, null, total)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        val bundleManifest = manifest ?: throw IOException("manifest.json missing")
        validateManifest(bundleManifest)
        return BundleData(
            manifest = bundleManifest,
            data = data ?: throw IOException("data.json missing"),
            wallpapers = wallpaperFiles
        )
    }

    private fun validateManifest(manifest: JSONObject) {
        if (manifest.optString("format") != BUNDLE_FORMAT) {
            throw IOException("Invalid backup format")
        }
        val version = manifest.optInt("version", -1)
        if (version < 1 || version > BUNDLE_VERSION) {
            throw IOException("Unsupported backup version")
        }
    }

    private fun copyLimited(input: InputStream, output: OutputStream?, currentTotal: Long): Long {
        val buffer = ByteArray(16 * 1024)
        var total = currentTotal
        val entryStart = currentTotal
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read.toLong()
            if (total > MAX_UNCOMPRESSED_BYTES || total - entryStart > MAX_ENTRY_BYTES) {
                throw IOException("Backup entry too large")
            }
            output?.write(buffer, 0, read)
        }
        return total
    }

    private fun validEntryName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.startsWith("\\") ||
            name.contains("\\") || name.contains('\u0000')
        ) return false
        return name.split("/").all { it.isNotBlank() && it != "." && it != ".." }
    }

    private fun safeFileName(name: String): Boolean =
        name.isNotBlank() && name == File(name).name && !name.contains("\\") &&
            name != "." && name != ".."

    private fun applyManifest(context: Context, manifest: JSONObject, wallpapers: Map<String, File>) {
        val snapshots = manifest.optJSONObject("prefs")
        snapshots?.optJSONObject("assistant")?.let { snapshot ->
            applyTypedPrefs(context.getSharedPreferences(AssistantPrefs.PREF, Context.MODE_PRIVATE), snapshot)
        }

        val appPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        snapshots?.optJSONObject("app_settings")?.let { applyTypedPrefs(appPrefs, it) }
        snapshots?.optJSONObject("launcher")?.let { applyTypedPrefs(appPrefs, it) }

        val files = manifest.optJSONObject("wallpapers") ?: return
        val editor = appPrefs.edit()
        val static = files.optJSONObject("static")
        if (static != null) {
            val source = wallpapers[static.optString("entry")]
            val destination = File(context.filesDir, "launcher_bg")
            val copied = source != null && runCatching {
                source.copyTo(destination, overwrite = true)
                destination.isFile
            }.getOrDefault(false)
            if (copied) editor.putString("launcher_wallpaper", destination.absolutePath)
            else editor.remove("launcher_wallpaper")
        } else {
            editor.remove("launcher_wallpaper")
        }

        val slideshowDir = LauncherWallpapers.dir(context)
        runCatching { LauncherWallpapers.clear(context) }
        val paths = JSONArray()
        val slideshow = files.optJSONArray("slideshow") ?: JSONArray()
        for (i in 0 until slideshow.length()) {
            if (paths.length() >= LauncherWallpapers.MAX_IMAGES) break
            val item = slideshow.optJSONObject(i) ?: continue
            val name = item.optString("name")
            if (!safeFileName(name)) continue
            val source = wallpapers[item.optString("entry")] ?: continue
            val destination = File(slideshowDir, name)
            val copied = runCatching {
                source.copyTo(destination, overwrite = true)
                destination.isFile
            }.getOrDefault(false)
            if (copied) paths.put(destination.absolutePath)
        }
        editor.putString("launcher_wallpaper_paths", paths.toString())
        editor.apply()
    }

    private suspend fun importRoot(
        context: Context,
        root: JSONObject,
        repository: AppRepository
    ): ImportResult? = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getDatabase(context)

            var noteCount = 0
            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until notesArr.length()) {
                val o = notesArr.getJSONObject(i)
                val title = o.optString("title")
                val content = o.optString("content")
                if (title.isEmpty() && content.isEmpty()) continue
                runCatching {
                    repository.insertNote(
                        NoteEntity(
                            title = title,
                            content = content,
                            colorHex = o.optString("colorHex", "#3B82F6"),
                            isPinned = o.optBoolean("isPinned"),
                            category = o.optString("category", "General"),
                            isPrivate = o.optBoolean("isPrivate"),
                            isTodo = o.optBoolean("isTodo"),
                            done = o.optBoolean("done"),
                            timestamp = o.optLong("timestamp")
                        )
                    )
                    noteCount++
                }
            }
            val legacyTodos = root.optJSONArray("todos")
            if (legacyTodos != null) {
                for (i in 0 until legacyTodos.length()) {
                    val o = legacyTodos.optJSONObject(i)
                    val text = o?.optString("text", "")?.trim() ?: ""
                    if (text.isEmpty()) continue
                    runCatching {
                        repository.insertNote(
                            NoteEntity(
                                title = text,
                                content = "",
                                colorHex = "#10B981",
                                category = "Tasks",
                                isTodo = true,
                                done = o.optBoolean("done", false),
                                timestamp = o.optLong("ts", System.currentTimeMillis())
                            )
                        )
                        noteCount++
                    }
                }
            }

            var bmCount = 0
            val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
            val existingUrls = db.bookmarkDao().getAllBookmarksOnce().map { it.url }.toSet()
            for (i in 0 until bmArr.length()) {
                val o = bmArr.getJSONObject(i)
                val url = o.optString("url")
                if (url in existingUrls) continue
                runCatching { repository.insertBookmark(o.optString("title"), url); bmCount++ }
            }

            var histCount = 0
            val histArr = root.optJSONArray("browser_history") ?: JSONArray()
            for (i in 0 until histArr.length()) {
                val o = histArr.getJSONObject(i)
                runCatching {
                    repository.insertHistory(o.optString("title"), o.optString("url"))
                    histCount++
                }
            }

            val sdArr = root.optJSONArray("speed_dials")
            if (sdArr != null) {
                for (i in 0 until sdArr.length()) {
                    val o = sdArr.getJSONObject(i)
                    runCatching {
                        repository.setSpeedDial(
                            o.getInt("digit"), o.getString("phoneNumber"), o.optString("label")
                        )
                    }
                }
            }

            val bnArr = root.optJSONArray("blocked_numbers")
            if (bnArr != null) {
                for (i in 0 until bnArr.length()) {
                    val o = bnArr.getJSONObject(i)
                    runCatching {
                        db.blockedNumberDao().insertBlockedNumber(
                            BlockedNumberEntity(
                                number = o.getString("number"),
                                reason = o.optString("reason", "User Blocked"),
                                timestamp = o.optLong("timestamp")
                            )
                        )
                    }
                }
            }

            var contactCount = 0
            val ctArr = root.optJSONArray("contacts")
            if (ctArr != null) {
                val existingNums = repository.getContactsOnce().flatMap {
                    it.phoneNumber.split(",").mapNotNull { p -> ContactNumbers.normalize(p) }
                }.toSet()
                for (i in 0 until ctArr.length()) {
                    val o = ctArr.getJSONObject(i)
                    val nums = o.optString("phoneNumber").split(",").map { it.trim() }
                    if (nums.any { ContactNumbers.normalize(it) in existingNums }) continue
                    runCatching {
                        repository.insertContact(
                            ContactEntity(
                                name = o.optString("name"),
                                phoneNumber = o.optString("phoneNumber"),
                                email = o.optString("email"),
                                isFavorite = o.optBoolean("isFavorite"),
                                groupName = o.optString("groupName", "General"),
                                isPrivate = o.optBoolean("isPrivate"),
                                avatarUri = o.optString("avatarUri").ifBlank { null },
                                company = o.optString("company"),
                                address = o.optString("address"),
                                birthday = o.optString("birthday"),
                                notes = o.optString("notes")
                            )
                        )
                        contactCount++
                    }
                }
            }

            val prefsJson = root.optJSONObject("prefs")
            if (prefsJson != null) {
                val e = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit()
                PREF_KEYS_BOOLEAN.forEach { k ->
                    if (prefsJson.has(k)) e.putBoolean(k, prefsJson.getBoolean(k))
                }
                PREF_KEYS_STRING.forEach { k ->
                    if (prefsJson.has(k)) e.putString(k, prefsJson.getString(k))
                }
                e.apply()
            }

            var calendarCount = 0
            val calendarArr = root.optJSONArray("calendar_events") ?: JSONArray()
            for (i in 0 until calendarArr.length()) {
                val o = calendarArr.optJSONObject(i) ?: continue
                val startAt = o.optLong("startAt", 0L)
                if (startAt <= 0L) continue
                runCatching {
                    val event = CalendarEventEntity(
                        title = o.optString("title", "Event"),
                        details = o.optString("details"),
                        startAt = startAt,
                        endAt = o.optLong("endAt", startAt + 3_600_000L),
                        reminderMinutes = 0,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                    repository.insertCalendarEvent(event)
                    calendarCount++
                }
            }

            ImportResult(noteCount, true, bmCount, histCount, contactCount, calendarCount)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private data class BundleData(
        val manifest: JSONObject,
        val data: JSONObject,
        val wallpapers: Map<String, File>
    )
}

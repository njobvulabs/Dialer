package com.whatsgo2.app.core.call

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

data class CallRecording(val path: String, val peerJid: String, val createdAt: Long, val durationSec: Int)

object CallRecordings {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun dir(context: Context) = File(context.filesDir, "recordings")

    fun newFile(context: Context, peerJid: String, at: Long = System.currentTimeMillis()) =
        File(dir(context), "${at}__${peerJid.replace('/', '_')}.wav")

    fun changed() { _version.value += 1 }

    suspend fun list(context: Context): List<CallRecording> = withContext(Dispatchers.IO) {
        dir(context).listFiles().orEmpty().mapNotNull { f ->
            val name = f.name.removeSuffix(".wav")
            val at = name.substringBefore("__").toLongOrNull() ?: return@mapNotNull null
            if (f.length() <= 44) return@mapNotNull null
            CallRecording(f.absolutePath, name.substringAfter("__"), at, ((f.length() - 44) / (Wav.RATE * 2)).toInt())
        }.sortedByDescending { it.createdAt }
    }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) { File(path).delete(); changed() }
}

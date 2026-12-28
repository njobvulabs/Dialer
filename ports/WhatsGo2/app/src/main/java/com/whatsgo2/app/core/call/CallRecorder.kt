package com.whatsgo2.app.core.call

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue

internal class CallRecorder(private val context: Context) {
    private val mic = ConcurrentLinkedQueue<ByteArray>()
    private val peer = ConcurrentLinkedQueue<ByteArray>()
    private val temp = File(context.cacheDir, "call_rec_${System.nanoTime()}.wav")
    private var out: RandomAccessFile? = null
    private var job: Job? = null
    private var written = 0L

    fun micFrame(pcm: ByteArray) {
        mic.add(pcm)
        while (mic.size > MAX_QUEUED) mic.poll()
    }

    fun peerFrame(pcm: ByteArray) {
        peer.add(pcm)
        while (peer.size > MAX_QUEUED) peer.poll()
    }

    fun start(scope: CoroutineScope, seed: ByteArray? = null) {
        if (job != null) return
        temp.parentFile?.mkdirs()
        val file = RandomAccessFile(temp, "rw")
        file.setLength(0)
        file.write(ByteArray(HEADER_BYTES))
        if (seed != null) { file.write(seed); written += seed.size }
        out = file
        job = scope.launch(Dispatchers.IO) {
            var next = System.nanoTime()
            while (isActive) {
                val a = mic.poll()
                val b = peer.poll()
                val bytes = maxOf(a?.size ?: 0, b?.size ?: 0, SILENCE_BYTES)
                val mixed = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val ba = a?.let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN) }
                val bb = b?.let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN) }
                for (i in 0 until bytes / 2) {
                    val x = if (ba != null && i * 2 + 1 < ba.limit()) ba.getShort(i * 2).toInt() else 0
                    val y = if (bb != null && i * 2 + 1 < bb.limit()) bb.getShort(i * 2).toInt() else 0
                    mixed.putShort((x + y).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                }
                file.write(mixed.array())
                written += bytes
                next += FRAME_NANOS
                val wait = (next - System.nanoTime()) / 1_000_000
                if (wait > 0) delay(wait) else if (wait < -500) next = System.nanoTime()
            }
        }
    }

    suspend fun finishTo(dest: File): Boolean {
        job?.cancelAndJoin()
        job = null
        val file = out ?: return false
        out = null
        return try {
            file.seek(0)
            file.write(Wav.header(written.toInt()))
            file.close()
            dest.parentFile?.mkdirs()
            temp.copyTo(dest, overwrite = true)
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { file.close() }
            temp.delete()
        }
    }

    val seconds: Int get() = (written / (Wav.RATE * 2)).toInt()

    private companion object {
        const val HEADER_BYTES = 44
        const val SILENCE_BYTES = 1920
        const val MAX_QUEUED = 12
        const val FRAME_NANOS = 60_000_000L
    }
}

package com.whatsgo2.app.core.call

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.whatsgo2.app.core.ChatSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.sin

internal object Wav {
    const val RATE = 16_000

    fun header(dataLen: Int, rate: Int = RATE): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        header.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        header.putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        header.put("data".toByteArray()).putInt(dataLen)
        return header.array()
    }

    fun write(file: File, pcm: ByteArray, rate: Int = RATE) {
        file.parentFile?.mkdirs()
        file.outputStream().use { it.write(header(pcm.size, rate)); it.write(pcm) }
    }

    fun readPcm16k(file: File): ByteArray? = runCatching {
        val bytes = file.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return null
        var pos = 12
        var channels = 1
        var rate = RATE
        var bits = 16
        var dataStart = -1
        var dataLen = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val len = bb.getInt(pos + 4)
            if (id == "fmt ") {
                channels = bb.getShort(pos + 10).toInt().coerceAtLeast(1)
                rate = bb.getInt(pos + 12)
                bits = bb.getShort(pos + 22).toInt()
            } else if (id == "data") {
                dataStart = pos + 8
                dataLen = if (len < 0 || dataStart + len > bytes.size) bytes.size - dataStart else len
                break
            }
            pos += 8 + len + (len and 1)
        }
        if (dataStart < 0 || bits != 16) return null
        val frames = dataLen / (2 * channels)
        val mono = ShortArray(frames) { i ->
            var sum = 0
            for (c in 0 until channels) sum += bb.getShort(dataStart + (i * channels + c) * 2)
            (sum / channels).toShort()
        }
        val outCount = (frames.toLong() * RATE / rate).toInt()
        val out = ByteBuffer.allocate(outCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outCount) {
            val src = i.toDouble() * rate / RATE
            val a = src.toInt().coerceAtMost(frames - 1)
            val b = (a + 1).coerceAtMost(frames - 1)
            val f = src - a
            out.putShort((mono[a] * (1 - f) + mono[b] * f).toInt().toShort())
        }
        out.array()
    }.getOrNull()
}

object VoicemailGreeting {
    private const val MAX_RECORD_SEC = 30
    private const val MAX_IMPORT_SEC = 30

    fun file(context: Context) = File(context.filesDir, "voicemail/greeting.wav")

    fun exists(context: Context) = file(context).let { it.exists() && it.length() > 44 }

    fun delete(context: Context) { file(context).delete() }

    fun seconds(context: Context): Int = if (exists(context)) ((file(context).length() - 44) / (Wav.RATE * 2)).toInt() else 0

    fun defaultText(context: Context) = context.getString(com.whatsgo2.app.R.string.voicemail_default_greeting)

    suspend fun importAudio(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val pcm = runCatching { decodeTo16k(context, uri) }.getOrNull()
        if (pcm == null || pcm.size < 3200) false else { Wav.write(file(context), pcm); true }
    }

    private fun decodeTo16k(context: Context, uri: Uri): ByteArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; format = f; break }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val mono = ByteArrayOutputStream()
            var monoCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone && monoCount < MAX_IMPORT_SEC * rate) {
                if (!inputDone) {
                    val ix = codec.dequeueInputBuffer(10_000)
                    if (ix >= 0) {
                        val buf = codec.getInputBuffer(ix) ?: return null
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(ix, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(ix, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val ox = codec.dequeueOutputBuffer(info, 10_000)
                if (ox >= 0) {
                    val out = codec.getOutputBuffer(ox) ?: return null
                    out.position(info.offset)
                    out.limit(info.offset + info.size)
                    val shorts = out.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val frames = shorts.remaining() / channels
                    val bytes = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (f in 0 until frames) {
                        var sum = 0
                        for (c in 0 until channels) sum += shorts.get()
                        bytes.putShort((sum / channels).toShort())
                    }
                    mono.write(bytes.array())
                    monoCount += frames
                    codec.releaseOutputBuffer(ox, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                } else if (ox == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = codec.outputFormat
                    rate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                }
            }
            val src = ByteBuffer.wrap(mono.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val inCount = minOf(src.remaining(), MAX_IMPORT_SEC * rate)
            if (inCount <= 0 || rate <= 0) return null
            val outCount = (inCount.toLong() * Wav.RATE / rate).toInt()
            val out = ByteBuffer.allocate(outCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until outCount) {
                val pos = i.toDouble() * rate / Wav.RATE
                val a = pos.toInt().coerceAtMost(inCount - 1)
                val b = (a + 1).coerceAtMost(inCount - 1)
                val frac = pos - a
                out.putShort((src.get(a) * (1 - frac) + src.get(b) * frac).toInt().toShort())
            }
            return out.array()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun synthesize(context: Context, text: String): Boolean = withContext(Dispatchers.Main) {
        val tmp = File(context.cacheDir, "voicemail_tts_${System.nanoTime()}.wav").apply { parentFile?.mkdirs() }
        var engine: TextToSpeech? = null
        val done = withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                engine = TextToSpeech(context.applicationContext) { status ->
                    val tts = engine
                    if (status != TextToSpeech.SUCCESS || tts == null) {
                        if (cont.isActive) cont.resume(false); return@TextToSpeech
                    }
                    tts.language = Locale.getDefault()
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) { if (cont.isActive) cont.resume(true) }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { if (cont.isActive) cont.resume(false) }
                    })
                    val r = tts.synthesizeToFile(text, Bundle(), tmp, "voicemail")
                    if (r != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
                }
                cont.invokeOnCancellation { runCatching { engine?.shutdown() } }
            }
        } ?: false
        runCatching { engine?.shutdown() }
        val ok = done && withContext(Dispatchers.IO) {
            val pcm = Wav.readPcm16k(tmp)
            if (pcm == null || pcm.size < 3200) false else { Wav.write(file(context), pcm); true }
        }
        tmp.delete()
        ok
    }

    class Recorder(private val context: Context) {
        private var record: AudioRecord? = null
        private var job: Job? = null
        private val data = ByteArrayOutputStream()

        @SuppressLint("MissingPermission")
        fun start(scope: CoroutineScope, onLimit: () -> Unit): Boolean {
            val min = AudioRecord.getMinBufferSize(Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, Wav.RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192)
                )
            }.getOrNull() ?: return false
            if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
            record = rec
            rec.startRecording()
            job = scope.launch(Dispatchers.IO) {
                val buf = ByteArray(3200)
                val limit = Wav.RATE * 2 * MAX_RECORD_SEC
                while (isActive && data.size() < limit) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) synchronized(data) { data.write(buf, 0, n) }
                }
                if (isActive) withContext(Dispatchers.Main) { onLimit() }
            }
            return true
        }

        fun stop(): Boolean {
            job?.cancel(); job = null
            record?.let { runCatching { it.stop() }; it.release() }
            record = null
            val pcm = synchronized(data) { data.toByteArray() }
            if (pcm.size < Wav.RATE) return false
            Wav.write(file(context), pcm)
            return true
        }

        fun cancel() {
            job?.cancel(); job = null
            record?.let { runCatching { it.stop() }; it.release() }
            record = null
        }
    }
}

internal class VoicemailTaker(
    private val context: Context,
    private val session: ChatSession,
    private val callId: String,
    private val maxSec: Int,
    private val recordFromAnswer: Boolean,
    private val beepEnabled: Boolean = true,
    private val includeGreeting: Boolean = true
) {
    private val data = Any()
    private var mix = ByteArray(0)
    private var callerPos = 0
    private var ourPos = if (recordFromAnswer) Wav.RATE * 2 * 400 / 1000 else 0
    private var callerBytes = 0
    private val maxBytes = Wav.RATE * 2 * maxSec
    @Volatile private var recording = recordFromAnswer
    private var job: Job? = null

    private fun addAt(pos: Int, pcm: ByteArray) {
        val end = pos + pcm.size
        if (mix.size < end) mix = mix.copyOf(maxOf(end, mix.size * 2))
        val src = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val dst = ByteBuffer.wrap(mix).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i + 1 < pcm.size) {
            val sum = dst.getShort(pos + i) + src.getShort(i)
            dst.putShort(pos + i, sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            i += 2
        }
    }

    fun onFrame(pcm: ByteArray) {
        if (!recording) return
        synchronized(data) {
            if (callerBytes >= maxBytes) return
            addAt(callerPos, pcm)
            callerPos += pcm.size
            callerBytes += pcm.size
        }
    }

    fun start(scope: CoroutineScope, onLimit: () -> Unit) {
        if (job != null) return
        job = scope.launch(Dispatchers.Default) {
            val greeting = withContext(Dispatchers.IO) { Wav.readPcm16k(VoicemailGreeting.file(context)) }
            val frameBytes = FRAME_SAMPLES * 2
            var next = System.nanoTime()
            suspend fun send(frame: ByteArray) {
                session.pushCallAudioFrame(callId, frame)
                next += FRAME_NANOS
                val wait = (next - System.nanoTime()) / 1_000_000
                if (wait > 0) delay(wait) else if (wait < -500) next = System.nanoTime()
            }
            suspend fun sendAll(pcm: ByteArray) {
                var i = 0
                while (i < pcm.size && isActive) {
                    val frame = ByteArray(frameBytes)
                    System.arraycopy(pcm, i, frame, 0, minOf(frameBytes, pcm.size - i))
                    if (includeGreeting) synchronized(data) { addAt(ourPos, frame); ourPos += frame.size }
                    send(frame)
                    i += frameBytes
                }
            }
            delay(400)
            if (greeting != null) sendAll(greeting)
            if (beepEnabled) sendAll(beep())
            synchronized(data) { if (!recordFromAnswer) callerPos = ourPos }
            recording = true
            val silence = ByteArray(frameBytes)
            while (isActive && synchronized(data) { callerBytes } < maxBytes) send(silence)
            if (isActive) withContext(Dispatchers.Main) { onLimit() }
        }
    }

    fun stop(): ByteArray {
        recording = false
        job?.cancel(); job = null
        return synchronized(data) { mix.copyOf(maxOf(callerPos, ourPos).coerceAtMost(mix.size)) }
    }

    private fun beep(): ByteArray {
        val n = Wav.RATE * 450 / 1000
        val out = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) {
            val fade = minOf(1.0, minOf(i, n - i) / 400.0)
            out.putShort((sin(2 * PI * 880 * i / Wav.RATE) * 9000 * fade).toInt().toShort())
        }
        return out.array()
    }

    companion object {
        const val FRAME_SAMPLES = 960
        const val FRAME_NANOS = 60_000_000L
    }
}

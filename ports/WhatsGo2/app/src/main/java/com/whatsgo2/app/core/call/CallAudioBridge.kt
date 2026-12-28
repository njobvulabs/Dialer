package com.whatsgo2.app.core.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.whatsgo2.app.core.ChatSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

object CallAudioBridge {
    private const val SAMPLE_RATE = 16000
    private const val FRAME_SAMPLES = SAMPLE_RATE * 60 / 1000 // 60ms = 960 samples

    private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null
    private var playbackJob: Job? = null
    private var playbackFrames: Channel<ByteArray>? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var audioManager: AudioManager? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var focusGranted = false

    private val muted = AtomicBoolean(false)

    fun start(context: Context, session: ChatSession, callId: String, scope: CoroutineScope) {
        if (recordJob != null) return

        val appCtx = context.applicationContext
        if (ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        audioManager = (appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also { am ->
            previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            focusGranted = am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            am.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        muted.set(false)

        startPlayback()
        val frames = Channel<ByteArray>(8, BufferOverflow.DROP_OLDEST)
        playbackFrames = frames
        playbackJob = scope.launch(Dispatchers.IO) {
            for (pcm in frames) {
                val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
                val samples = ShortArray(pcm.size / 2) { bb.short }
                val track = audioTrack?.takeIf { it.state == AudioTrack.STATE_INITIALIZED }
                track?.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            }
        }
        recordJob = scope.launch(Dispatchers.IO) {
            val previousPriority = Process.getThreadPriority(Process.myTid())
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            try {
                if (ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    try {
                        startCapture(session, callId)
                    } catch (_: SecurityException) {
                        // Permission can be revoked after the check.
                    }
                }
            } finally {
                Process.setThreadPriority(previousPriority)
            }
        }
    }

    private fun startPlayback() {
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(format)
            // slightly larger than the bare minimum to smooth out jitter / underruns
            .setBufferSizeInBytes(maxOf(minBuf, FRAME_SAMPLES * 2 * 3))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        audioTrack?.play()
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private suspend fun startCapture(session: ChatSession, callId: String) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, FRAME_SAMPLES * 2 * 2)
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return
        }

        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
        }

        val buf = ShortArray(FRAME_SAMPLES)
        try {
            recorder.startRecording()
            while (currentCoroutineContext()[Job]?.isActive != false) {
                val n = recorder.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                if (n > 0 && !muted.get()) {
                    val bytes = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until n) bytes.putShort(buf[i])
                    micTap?.invoke(bytes.array())
                    session.pushCallAudioFrame(callId, bytes.array())
                }
            }
        } finally {
            runCatching { echoCanceler?.release() }
            runCatching { noiseSuppressor?.release() }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }


    @Volatile var tap: ((ByteArray) -> Unit)? = null
    @Volatile var peerTap: ((ByteArray) -> Unit)? = null
    @Volatile var micTap: ((ByteArray) -> Unit)? = null

    fun playbackFrame(pcm: ByteArray) {
        tap?.invoke(pcm)
        peerTap?.invoke(pcm)
        playbackFrames?.trySend(pcm)
    }

    fun setMuted(value: Boolean) {
        muted.set(value)
    }

    fun isMuted(): Boolean = muted.get()

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        playbackFrames?.close()
        playbackFrames = null
        playbackJob?.cancel()
        playbackJob = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        audioManager?.let { am ->
            am.mode = previousAudioMode
            if (focusGranted) {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
        audioManager = null
        focusGranted = false
        muted.set(false)
    }
}

package com.whatsgo2.app.core.call

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Video plumbing between the camera / screen and meowcaller (Annex-B H.264 access units).
 *
 *  send:    CameraX ImageAnalysis -> MediaCodec encoder -> sink(accessUnit, durationMs) -> Go SendVideo
 *  receive: Go callback -> onRemoteFrame(key) -> MediaCodec decoder -> TextureView surface
 *
 * Remote key: "" for a 1:1 call, the participant's JID in a group call.
 */
object CallVideoBridge {
    private const val TAG = "CallVideo"
    // Portrait 3:4 at about 720 x 960: sharp on a phone screen and still light enough for the relay.
    private const val FPS = 20
    private const val BITRATE = 1_300_000
    private val CAPTURE_SIZE = Size(960, 720)

    data class RemoteState(
        val orientations: Map<String, Int> = emptyMap(),
        val sizes: Map<String, Pair<Int, Int>> = emptyMap(),
        val remoteKeys: Set<String> = emptySet()
    )
    private val _remoteState = MutableStateFlow(RemoteState())
    val remoteState: StateFlow<RemoteState> = _remoteState
    /** Set by the local PreviewView while it is on screen. */
    val previewProvider = MutableStateFlow<Preview.SurfaceProvider?>(null)

    // ---- remote decoding
    private val surfaces = ConcurrentHashMap<String, Surface>()
    private val decoders = ConcurrentHashMap<String, H264Decoder>()
    private data class RemoteFrame(val key: String, val orientation: Int, val data: ByteArray, val generation: Long)
    private val frames = Channel<RemoteFrame>(8, BufferOverflow.DROP_OLDEST)
    private val decodeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var generation = 0L
    init { decodeScope.launch { for (frame in frames) if (frame.generation == generation) decode(frame) } }

    fun attachSurface(key: String, surface: Surface) {
        surfaces.put(key, surface)?.let { runCatching { it.release() } }
        decoders.remove(key)?.release()                           // restart on the next keyframe
    }

    fun detachSurface(key: String) {
        decoders.remove(key)?.release()
        surfaces.remove(key)?.let { runCatching { it.release() } }
    }

    fun setOrientation(key: String, quarterTurns: Int) {
        _remoteState.update { it.copy(orientations = it.orientations + (key to (quarterTurns and 3))) }
    }

    fun onRemoteFrame(key: String, orientation: Int, data: ByteArray) {
        frames.trySend(RemoteFrame(key, orientation, data, generation))
    }

    private fun decode(frame: RemoteFrame) {
        val (key, orientation, data) = frame
        if (orientation >= 0) setOrientation(key, orientation)
        _remoteState.update { it.copy(remoteKeys = it.remoteKeys + key) }
        val surface = surfaces[key] ?: return
        val d = decoders.getOrPut(key) { H264Decoder(surface) { w, h ->
            _remoteState.update { it.copy(sizes = it.sizes + (key to (w to h))) }
        } }
        if (!d.feed(data)) { decoders.remove(key, d); d.release() }
    }

    // ---- local capture
    private val analyzerExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    @Volatile private var encoder: H264Encoder? = null
    @Volatile private var sink: ((ByteArray, Long) -> Unit)? = null
    @Volatile private var onOrientation: ((Int) -> Unit)? = null
    private var lastFrameNs = 0L
    private val converter = YuvConverter()

    fun setCallbacks(sink: (ByteArray, Long) -> Unit, onOrientation: (Int) -> Unit) {
        this.sink = sink; this.onOrientation = onOrientation
    }

    /** The peer asked for a keyframe (PLI/FIR) or just (re)joined. */
    fun requestKeyFrame() { encoder?.requestKeyFrame() }

    suspend fun bind(ctx: Context, owner: LifecycleOwner, front: Boolean, preview: Preview.SurfaceProvider?) {
        val p = awaitProvider(ctx)
        provider = p
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(CAPTURE_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                ).build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(analyzerExecutor, ImageAnalysis.Analyzer { img -> analyze(img) }) }
        val cases = ArrayList<UseCase>(2).apply {
            add(analysis)
            preview?.let { sp -> add(Preview.Builder().build().also { it.setSurfaceProvider(sp) }) }
        }
        p.unbindAll()
        runCatching {
            p.bindToLifecycle(
                owner,
                if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                *cases.toTypedArray()
            )
        }.onFailure { Log.w(TAG, "camera bind failed: ${it.message}") }
        requestKeyFrame()
    }

    fun stopCapture() {
        runCatching { provider?.unbindAll() }
        encoder?.release(); encoder = null
    }

    fun releaseAll() {
        generation++
        sink = null
        onOrientation = null
        stopCapture()
        decoders.values.forEach { it.release() }
        decoders.clear()
        _remoteState.value = RemoteState()
    }

    private fun analyze(img: ImageProxy) {
        try {
            val ts = img.imageInfo.timestamp
            if (ts - lastFrameNs < 1_000_000_000L / FPS - 8_000_000L) return
            lastFrameNs = ts
            val rotation = img.imageInfo.rotationDegrees
            val (w, h) = converter.uprightSize(img.width, img.height, rotation)
            var e = encoder
            if (e == null || e.w != w || e.h != h) {
                e?.release()
                val out = sink ?: return
                e = H264Encoder(w, h, FPS, BITRATE, out).also { encoder = it }
                // the picture is sent upright, so the other side must not turn it again
                onOrientation?.invoke(0)
            }
            e.encode(
                Array(3) { YuvPlane(img.planes[it].buffer, img.planes[it].rowStride, img.planes[it].pixelStride) },
                img.width, img.height, rotation, converter, ts / 1000
            )
        } catch (t: Throwable) {
            Log.w(TAG, "encode failed: ${t.message}")
        } finally {
            img.close()
        }
    }

    private suspend fun awaitProvider(ctx: Context): ProcessCameraProvider =
        suspendCancellableCoroutine { cont ->
            val f = ProcessCameraProvider.getInstance(ctx.applicationContext)
            f.addListener({ cont.resume(f.get()) }, ContextCompat.getMainExecutor(ctx))
        }

    // ------------------------------------------------------------ H.264 helpers

    internal fun hasNal(d: ByteArray, type: Int): Boolean {
        var i = 0
        while (i + 3 < d.size) {
            if (d[i] == 0.toByte() && d[i + 1] == 0.toByte()) {
                if (d[i + 2] == 1.toByte()) {
                    if ((d[i + 3].toInt() and 0x1f) == type) return true
                    i += 3; continue
                } else if (d[i + 2] == 0.toByte() && i + 4 < d.size && d[i + 3] == 1.toByte()) {
                    if ((d[i + 4].toInt() and 0x1f) == type) return true
                    i += 4; continue
                }
            }
            i++
        }
        return false
    }

    private class H264Decoder(private val surface: Surface, private val onSize: (Int, Int) -> Unit) {
        private var codec: MediaCodec? = null
        private val info = MediaCodec.BufferInfo()

        /** false = unrecoverable, caller drops this decoder and starts over on the next keyframe. */
        @Synchronized
        fun feed(au: ByteArray): Boolean {
            try {
                var c = codec
                if (c == null) {
                    if (!hasNal(au, 7)) return true                    // wait for SPS/PPS + IDR
                    c = MediaCodec.createDecoderByType("video/avc").apply {
                        val f = MediaFormat.createVideoFormat("video/avc", 640, 480)
                        // a picture may be tall or wide, and the phone turns while calling
                        f.setInteger(MediaFormat.KEY_MAX_WIDTH, 1920)
                        f.setInteger(MediaFormat.KEY_MAX_HEIGHT, 1920)
                        configure(f, surface, null, 0)
                        start()
                    }
                    codec = c
                }
                val i = c.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val b = c.getInputBuffer(i)
                    if (b != null && b.capacity() >= au.size) {
                        b.clear(); b.put(au)
                        c.queueInputBuffer(i, 0, au.size, System.nanoTime() / 1000, 0)
                    } else c.queueInputBuffer(i, 0, 0, 0, 0)
                }
                while (true) {
                    val o = c.dequeueOutputBuffer(info, 0)
                    when {
                        o >= 0 -> c.releaseOutputBuffer(o, true)
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> c.outputFormat.let {
                            onSize(it.getInteger(MediaFormat.KEY_WIDTH), it.getInteger(MediaFormat.KEY_HEIGHT))
                        }
                        o == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                        else -> break
                    }
                }
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "decode failed: ${t.message}")
                return false
            }
        }

        @Synchronized
        fun release() {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            codec = null
        }
    }
}

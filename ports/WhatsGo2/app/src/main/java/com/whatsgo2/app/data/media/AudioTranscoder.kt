package com.whatsgo2.app.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.whatsgo2.app.core.OggOpusWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder

internal suspend fun getAudioDuration(context: Context, filePath: String): Int =
    withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(filePath)
            val durationStr =
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            retriever.release()
            // whole seconds, rounded up, so a short clip never reports 0 seconds
            durationStr?.toLongOrNull()?.let { ((it + 999) / 1000).toInt() } ?: 0
        }.getOrDefault(0)
    }

internal const val WAVEFORM_SAMPLES = 64

internal fun shapeWaveform(levels: DoubleArray): ByteArray {
    val n = levels.size
    if (n == 0 || levels.all { it <= 0.0 }) return ByteArray(WAVEFORM_SAMPLES) { 4 }
    val smooth = DoubleArray(n) { i ->
        val a = levels[(i - 1).coerceAtLeast(0)]
        val b = levels[i]
        val c = levels[(i + 1).coerceAtMost(n - 1)]
        0.25 * a + 0.5 * b + 0.25 * c
    }
    val sorted = smooth.sortedArray()
    val ref = sorted[((n - 1) * 0.95).toInt()].coerceAtLeast(sorted[n - 1] * 0.5).coerceAtLeast(1.0)
    return ByteArray(n) {
        (Math.pow((smooth[it] / ref).coerceIn(0.0, 1.0), 0.6) * 100).toInt().coerceIn(4, 100).toByte()
    }
}

internal suspend fun generateWaveform(filePath: String): ByteArray? =
    withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(filePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val durationUs = format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
            val sums = DoubleArray(WAVEFORM_SAMPLES)
            val counts = LongArray(WAVEFORM_SAMPLES)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                ensureActive()
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = codec.dequeueOutputBuffer(info, 10_000)
                if (index >= 0) {
                    if (info.size > 0) {
                        val bucket = ((info.presentationTimeUs * WAVEFORM_SAMPLES) / durationUs)
                            .toInt().coerceIn(0, WAVEFORM_SAMPLES - 1)
                        val buffer = codec.getOutputBuffer(index)!!
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val samples = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (samples.hasRemaining()) {
                            val v = samples.get().toDouble()
                            sums[bucket] += v * v
                            counts[bucket]++
                        }
                    }
                    codec.releaseOutputBuffer(index, false)
                    outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                }
            }
            shapeWaveform(DoubleArray(WAVEFORM_SAMPLES) { if (counts[it] > 0) kotlin.math.sqrt(sums[it] / counts[it]) else 0.0 })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

/**
 * Converts the audio track of [inputPath] to mono Ogg Opus, optionally only the part between
 * [startMs] and [endMs]. Returns the new file's path (or [inputPath] itself when it already fits),
 * or null if it can't be converted.
 */
internal suspend fun convertAudioToOpus(
    context: Context,
    inputPath: String,
    startMs: Long = 0L,
    endMs: Long = Long.MAX_VALUE,
    bitrate: Int = 24_000,
    onProgress: (Float) -> Unit
): String? =
    withContext(Dispatchers.IO) {
        val trimmed = startMs > 0L || endMs != Long.MAX_VALUE
        val startUs = startMs * 1000
        val endUs = if (endMs == Long.MAX_VALUE) Long.MAX_VALUE else endMs * 1000
        val outputFile = File(context.cacheDir, "share/voice_${System.nanoTime()}.ogg").apply { parentFile?.mkdirs() }
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var ogg: OggOpusWriter? = null
        try {
            extractor.setDataSource(inputPath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: return@withContext null
            extractor.selectTrack(track)
            val inFmt = extractor.getTrackFormat(track)
            val inMime = inFmt.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) else 0L
            var reported = -1
            var srcRate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcCh = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            // Fast path: already mono Ogg/Opus → no work
            if (!trimmed && inMime == "audio/opus" && srcCh == 1 &&
                (inputPath.endsWith(".ogg", true) || inputPath.endsWith(".opus", true))
            ) return@withContext inputPath

            val dec = MediaCodec.createDecoderByType(inMime)
            decoder = dec
            dec.configure(inFmt, null, null, 0)
            dec.start()

            val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, 48000, 1)
            encFmt.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            encoder = enc
            enc.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()

            val writer = OggOpusWriter(outputFile, 48000)
            ogg = writer
            val eInfo = MediaCodec.BufferInfo()
            var packets = 0
            var encDone = false
            var pts = 0L

            fun drain(timeoutUs: Long) {
                while (true) {
                    ensureActive()
                    val o = enc.dequeueOutputBuffer(eInfo, timeoutUs)
                    if (o < 0) return
                    if (eInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && eInfo.size > 0) {
                        val b = enc.getOutputBuffer(o)!!
                        b.position(eInfo.offset); b.limit(eInfo.offset + eInfo.size)
                        val pkt = ByteArray(eInfo.size)
                        b.get(pkt)
                        writer.packet(pkt)
                        packets++
                    }
                    enc.releaseOutputBuffer(o, false)
                    if (eInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        encDone = true
                        return
                    }
                }
            }

            val frame = ShortArray(960)           // 20 ms @ 48 kHz
            var fill = 0
            fun queueFrame(len: Int, eos: Boolean) {
                while (true) {
                    ensureActive()
                    val idx = enc.dequeueInputBuffer(2_000)
                    if (idx >= 0) {
                        val buf = enc.getInputBuffer(idx)!!
                        buf.clear(); buf.order(ByteOrder.LITTLE_ENDIAN)
                        for (k in 0 until len) buf.putShort(frame[k])
                        enc.queueInputBuffer(
                            idx, 0, len * 2, pts,
                            if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                        )
                        pts += len * 1_000_000L / 48000
                        return
                    }
                    drain(0)
                }
            }
            fun emit(s: Short) {
                frame[fill++] = s
                if (fill == 960) { queueFrame(960, false); fill = 0; drain(0) }
            }

            // streaming linear resampler state
            var step = srcRate / 48000.0
            var p = 0.0
            var prev: Short = 0
            var mono = ShortArray(8192)

            // silence the file has before its sound begins has to be kept, or the sound runs early
            var leading = trimmed

            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            while (!outDone) {
                ensureActive()
                if (!inDone) {
                    val i = dec.dequeueInputBuffer(2_000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            dec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 2_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = dec.outputFormat
                        srcRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        srcCh = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        step = srcRate / 48000.0
                    }
                    o >= 0 -> {
                        if (info.size > 0) {
                            val clipUs = (if (endUs < durationUs) endUs else durationUs) - startUs
                            if (clipUs > 0L) {
                                val done = (info.presentationTimeUs - startUs).coerceAtLeast(0L)
                                val percent = (done * 100 / clipUs).toInt().coerceIn(0, 99)
                                if (percent > reported) {
                                    reported = percent
                                    onProgress(percent / 100f)
                                }
                            }
                            val bb = dec.getOutputBuffer(o)!!
                            bb.position(info.offset); bb.limit(info.offset + info.size)
                            val sb = bb.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val decoded = sb.remaining() / srcCh
                            val kept = clipRange(info.presentationTimeUs, decoded, srcRate, startUs, endUs)
                            val frames = if (decoded > 0) kept.last - kept.first + 1 else 0
                            if (frames > 0) {
                                if (leading) {
                                    leading = false
                                    val gapUs = info.presentationTimeUs - startUs
                                    val longestUs = if (endUs == Long.MAX_VALUE) gapUs else minOf(gapUs, endUs - startUs)
                                    // shorter gaps are rounding in the file's own timestamps
                                    if (longestUs > 40_000L) repeat((longestUs * 48 / 1000).toInt()) { emit(0) }
                                }
                                sb.position(sb.position() + kept.first * srcCh)
                                if (mono.size < frames) mono = ShortArray(frames)
                                if (srcCh == 1) sb.get(mono, 0, frames)
                                else for (k in 0 until frames) {
                                    var sum = 0
                                    for (c in 0 until srcCh) sum += sb.get().toInt()
                                    mono[k] = (sum / srcCh).toShort()
                                }
                                while (p < frames - 1) {
                                    val i0 = Math.floor(p).toInt()
                                    val fr = p - i0
                                    val a = if (i0 < 0) prev.toInt() else mono[i0].toInt()
                                    val b = mono[i0 + 1].toInt()
                                    emit((a + (b - a) * fr).toInt().toShort())
                                    p += step
                                }
                                p -= frames
                                prev = mono[frames - 1]
                            }
                        }
                        dec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 ||
                            info.presentationTimeUs >= endUs
                        ) outDone = true
                    }
                }
            }

            queueFrame(fill, true)                // flush tail + EOS
            while (!encDone) {
                ensureActive()
                drain(10_000)
            }

            writer.close()
            ogg = null
            if (packets > 0) outputFile.absolutePath else { outputFile.delete(); null }
        } catch (e: Exception) {
            android.util.Log.e("AudioConvert", "convert failed", e)
            runCatching { ogg?.close() }
            outputFile.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        } finally {
            runCatching { encoder?.stop() }; runCatching { encoder?.release() }
            runCatching { decoder?.stop() }; runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }


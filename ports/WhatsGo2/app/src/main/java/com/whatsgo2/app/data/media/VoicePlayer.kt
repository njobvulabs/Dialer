package com.whatsgo2.app.data.media

import android.media.MediaPlayer
import android.os.SystemClock
import android.media.PlaybackParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a playing voice note or audio file came from, for the bar shown away from its chat. */
data class PlaybackSource(
    val chatJid: String,
    val chatName: String,
    val avatarPath: String?,
    val isChannel: Boolean,
    /** Who sent it: "You", a name or a number. */
    val sender: String,
    /** The file's name for an audio file, null for a voice note. */
    val fileName: String?,
    val isVoiceNote: Boolean,
    /** The recorded peaks (0..100) of a voice note, where it came with them. */
    val waveform: ByteArray? = null
)

/** The app's one player for voice notes, audio files and sticker sounds. */
class VoicePlayer {
    data class State(
        val messageId: String? = null,
        val playing: Boolean = false,
        val positionMs: Int = 0,
        val durationMs: Int = 0,
        /** Counts the clips started, so that a picture can restart together with its sound. */
        val run: Int = 0,
        /** Playback speed. Global preference: it survives between messages (1x -> 1.5x -> 2x -> 1x). */
        val speed: Float = 1f,
        /** Null for a sticker sound, which belongs to the screen it is on. */
        val source: PlaybackSource? = null
    )

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var speed = 1f
    private var run = 0

    // MediaPlayer's own position is unreliable for some voice notes (on some phones it bounces back
    // and forth while the sound plays fine), so the playhead runs on the clock from where the clip
    // started, was last moved to, or last resumed, at the playback speed.
    private var anchorMs = 0
    private var anchorAt = 0L
    private fun anchor(positionMs: Int) {
        anchorMs = positionMs
        anchorAt = SystemClock.elapsedRealtime()
    }

    /** Set by the open chat, to say what a clip it starts is. */
    var describe: ((messageId: String) -> PlaybackSource?)? = null

    /** Set by the open chat, called each time a voice note or audio file starts from the beginning. */
    var onClipStarted: ((messageId: String) -> Unit)? = null

    /** A sticker's sound always starts from the beginning, in step with its animation. */
    fun toggleSticker(key: String, path: String) {
        val playingNow = mutableState.value.let { it.messageId == key && it.playing }
        stop()
        if (!playingNow) play(key, path, stickerSound = true)
    }

    fun toggle(messageId: String, path: String) {
        val current = mutableState.value
        val activePlayer = player
        if (current.messageId == messageId && activePlayer != null) {
            if (current.playing) pause() else resume()
            return
        }
        play(messageId, path, stickerSound = false)
    }

    fun pause() {
        val current = mutableState.value
        if (!current.playing) return
        runCatching { player?.pause() }
        mutableState.value = current.copy(playing = false)
        ticker?.cancel()
    }

    /** Carries on with the clip that is paused. */
    fun resume() {
        val current = mutableState.value
        val paused = player ?: return
        if (current.playing) return
        applySpeed(paused)
        paused.start()
        anchor(current.positionMs)
        mutableState.value = current.copy(playing = true)
        startTicker()
    }

    private fun play(messageId: String, path: String, stickerSound: Boolean) {
        stop()
        val nextPlayer = MediaPlayer()
        speedChanged = false
        try {
            nextPlayer.setDataSource(path)
            nextPlayer.prepare()
            nextPlayer.setOnCompletionListener { stop() }
            if (!stickerSound) applySpeed(nextPlayer)
            nextPlayer.start()
        } catch (_: Exception) {
            nextPlayer.release()
            return
        }
        player = nextPlayer
        val source = if (stickerSound) null else describe?.invoke(messageId)
        mutableState.value = State(messageId, true, 0, nextPlayer.duration, ++run, speed, source)
        anchor(0)
        startTicker()
        if (!stickerSound) onClipStarted?.invoke(messageId)
    }

    /** Jump to [fraction] (0..1) of the current clip. Works while playing or paused. */
    fun seekToFraction(fraction: Float) {
        val p = player ?: return
        val duration = mutableState.value.durationMs
        if (duration <= 0) return
        val target = (fraction.coerceIn(0f, 1f) * duration).toInt()
        runCatching { p.seekTo(target) }
        anchor(target)
        mutableState.value = mutableState.value.copy(positionMs = target)
    }

    /** Seek inside this message; if it is not the active clip yet, start it and jump there. */
    fun seekOrPlayFrom(messageId: String, path: String, fraction: Float) {
        if (mutableState.value.messageId != messageId || player == null) toggle(messageId, path)
        seekToFraction(fraction)
    }

    /** 1x -> 1.5x -> 2x -> 1x. */
    fun cycleSpeed() {
        anchor(mutableState.value.positionMs)
        speed = when {
            speed < 1.25f -> 1.5f
            speed < 1.75f -> 2f
            else -> 1f
        }
        val p = player
        // Setting params on a PAUSED MediaPlayer can start it on some devices, so only apply live
        // while playing; a paused clip picks the new speed up on resume (see toggle()).
        if (p != null && mutableState.value.playing) applySpeed(p)
        mutableState.value = mutableState.value.copy(speed = speed)
    }

    private fun applySpeed(p: MediaPlayer) {
        // Setting playback params, even at 1x, switches some phones' audio path to a time-stretching
        // one that stutters and reports jumpy positions; a clip at normal speed is left alone.
        if (speed == 1f && !speedChanged) return
        speedChanged = true
        runCatching { p.playbackParams = (p.playbackParams ?: PlaybackParams()).setSpeed(speed) }
    }
    private var speedChanged = false

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val activePlayer = player ?: break
                val elapsed = ((SystemClock.elapsedRealtime() - anchorAt) * speed).toInt()
                val duration = mutableState.value.durationMs
                val position = (anchorMs + elapsed).let { if (duration > 0) it.coerceAtMost(duration) else it }
                mutableState.value = mutableState.value.copy(positionMs = position)
                delay(100)
            }
        }
    }

    fun stop() {
        ticker?.cancel()
        runCatching { player?.release() }
        player = null
        mutableState.value = State(run = run, speed = speed)
    }
}

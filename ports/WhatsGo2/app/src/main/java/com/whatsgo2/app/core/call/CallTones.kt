package com.whatsgo2.app.core.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * Every call sound in one place, driven by the call state:
 *  incoming  -> ringtone + vibration (respects silent / vibrate mode)
 *  outgoing ringing -> ringback tone
 *  busy / declined / failed / ended -> short matching tones
 *  second call while busy -> call-waiting beep
 */
object CallTones {
    private val main = Handler(Looper.getMainLooper())
    private var key: String? = null
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var tone: ToneGenerator? = null

    fun onState(ctx: Context, s: CallUiState?) {
        val k = s?.let { "${it.direction}/${it.stage}" }
        if (k == key) return
        key = k
        stop()
        if (s == null || s.voicemail) return
        when (s.stage) {
            CallStage.INCOMING -> ring(ctx.applicationContext)
            CallStage.RINGING -> if (s.direction == CallDirection.OUTGOING) tone(ToneGenerator.TONE_SUP_RINGTONE, 0)
            CallStage.ACTIVE -> tone(ToneGenerator.TONE_PROP_ACK, 180)
            CallStage.BUSY -> tone(ToneGenerator.TONE_SUP_BUSY, 3_000)
            CallStage.DECLINED -> tone(ToneGenerator.TONE_SUP_BUSY, 1_500)
            CallStage.FAILED -> tone(ToneGenerator.TONE_SUP_ERROR, 1_500)
            CallStage.NO_ANSWER -> tone(ToneGenerator.TONE_PROP_PROMPT, 400)
            CallStage.ENDED -> if (s.durationSeconds > 0) tone(ToneGenerator.TONE_PROP_PROMPT, 350)
            else -> Unit
        }
    }

    /** Someone calls while you are already on a call. */
    fun callWaiting() {
        runCatching {
            val t = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70)
            t.startTone(ToneGenerator.TONE_SUP_CALL_WAITING, 1_800)
            main.postDelayed({ runCatching { t.release() } }, 2_200)
        }
    }

    private fun tone(type: Int, durationMs: Int) {
        runCatching {
            val t = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            tone = t
            t.startTone(type)
            if (durationMs > 0) main.postDelayed({ if (tone === t) stopTone() }, durationMs.toLong())
        }
    }

    @Suppress("DEPRECATION")
    private fun ring(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mode = am.ringerMode
        if (mode == AudioManager.RINGER_MODE_NORMAL && com.whatsgo2.app.core.CallPrefs.ring) {
            runCatching {
                val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    setDataSource(ctx, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        }
        if (mode != AudioManager.RINGER_MODE_SILENT && com.whatsgo2.app.core.CallPrefs.vibrate) {
            runCatching {
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return@runCatching
                val pattern = longArrayOf(0, 900, 900)
                if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, 0))
                else v.vibrate(pattern, 0)
                vibrator = v
            }
        }
    }

    private fun stopTone() {
        runCatching { tone?.stopTone() }
        runCatching { tone?.release() }
        tone = null
    }

    private fun stop() {
        main.removeCallbacksAndMessages(null)
        stopTone()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }
}
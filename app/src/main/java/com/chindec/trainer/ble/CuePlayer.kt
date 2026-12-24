package com.chindec.trainer.ble

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.chindec.trainer.R
import com.chindec.trainer.data.SettingsRepository
import java.util.Locale

/** Audio, haptic and spoken cues for countdown, ramp, hold start/end and rests. */
class CuePlayer(private val context: Context, private val settings: SettingsRepository) {

    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    /** Starts the text-to-speech engine (call when a session screen opens). */
    fun prepareVoice() {
        val existing = tts
        if (existing != null) {
            if (ttsReady) applyLanguage(existing)
            return
        }
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                tts?.let { if (ttsReady) applyLanguage(it) }
            }
        } catch (e: RuntimeException) {
            tts = null
        }
    }

    /** Speaks in the app's UI language (English or Spanish), whatever the phone's TTS default. */
    private fun applyLanguage(t: TextToSpeech) {
        val tag = context.getString(R.string.tts_language)
        try {
            val r = t.setLanguage(Locale.forLanguageTag(tag))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) t.setLanguage(Locale.getDefault())
        } catch (e: RuntimeException) {
            // keep engine default
        }
    }

    /** Speaks [text], replacing anything still being said. No-op when voice cues are off. */
    fun speak(text: String) {
        if (!settings.settings.value.voiceEnabled || !ttsReady) return
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cue")
        } catch (e: RuntimeException) {
            // engine died
        }
    }

    fun stopVoice() {
        try {
            tts?.stop()
        } catch (e: RuntimeException) {
            // ignore
        }
    }

    private val tone: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 100)
    } catch (e: RuntimeException) {
        null
    }

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }

    private fun beep(type: Int, ms: Int) {
        if (!settings.settings.value.soundEnabled) return
        try {
            tone?.startTone(type, ms)
        } catch (e: RuntimeException) {
            // audio unavailable
        }
    }

    private fun buzz(vararg pattern: Long) {
        if (!settings.settings.value.hapticsEnabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = if (pattern.size == 1) {
            VibrationEffect.createOneShot(pattern[0], VibrationEffect.DEFAULT_AMPLITUDE)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0L) + pattern, -1)
        }
        try {
            v.vibrate(effect)
        } catch (e: RuntimeException) {
            // ignore
        }
    }

    fun countdownTick() { beep(ToneGenerator.TONE_PROP_BEEP, 120); buzz(40) }
    fun rampStart() { beep(ToneGenerator.TONE_PROP_ACK, 250); buzz(90) }
    fun holdStart() { beep(ToneGenerator.TONE_PROP_BEEP2, 500); buzz(300) }
    fun holdTick() { beep(ToneGenerator.TONE_PROP_BEEP, 60) }
    fun holdEnd() { beep(ToneGenerator.TONE_PROP_NACK, 400); buzz(120, 80, 120) }
    fun restDone() { beep(ToneGenerator.TONE_CDMA_PIP, 600); buzz(200, 100, 200) }
    fun warning() { beep(ToneGenerator.TONE_SUP_ERROR, 700); buzz(500) }
}

package com.chindec.trainer.ble

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.chindec.trainer.data.SettingsRepository

/** Audio + haptic cues for countdown, ramp, hold start/end and rest completion. */
class CuePlayer(context: Context, private val settings: SettingsRepository) {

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

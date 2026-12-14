package com.example.services.vibration

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticService(private val context: Context) {

    @Volatile
    var enabled: Boolean = true

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun playWaveform(timings: LongArray, amplitudes: IntArray) {
        if (!enabled) return
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        } catch (_: SecurityException) {
        }
    }

    fun vibrateTap() = playWaveform(longArrayOf(0, 35), intArrayOf(0, 120))

    fun vibrateLeftTurn() = playWaveform(longArrayOf(0, 180), intArrayOf(0, 210))

    fun vibrateRightTurn() = playWaveform(longArrayOf(0, 120, 90, 120), intArrayOf(0, 210, 0, 210))

    fun vibrateCaution() = playWaveform(longArrayOf(0, 150, 80, 150), intArrayOf(0, 230, 0, 230))

    fun vibrateUrgent() = playWaveform(
        longArrayOf(0, 200, 70, 200, 70, 240),
        intArrayOf(0, 255, 0, 255, 0, 255)
    )

    fun vibrateOffRoute() = vibrateUrgent()

    fun vibrateArrival() = playWaveform(
        longArrayOf(0, 90, 60, 130, 60, 240),
        intArrayOf(0, 160, 0, 210, 0, 255)
    )
}

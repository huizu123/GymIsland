package com.gymisland.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object AlertFeedback {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun triggerRestComplete(context: Context, playSound: Boolean, vibrate: Boolean) {
        if (vibrate) {
            triggerVibration(context)
        }
        if (playSound) {
            triggerBriefChime(context)
        }
    }

    private fun triggerVibration(context: Context) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator != null && vibrator.hasVibrator()) {
                // 三段干脆利落的节奏震动，适配 vivo X 轴线性马达
                val timings = longArrayOf(0L, 140L, 90L, 140L, 90L, 260L)
                val amplitudes = intArrayOf(0, 220, 0, 220, 0, 255)
                val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
                vibrator.vibrate(effect)
            }
        } catch (_: Exception) {
        }
    }

    private fun triggerBriefChime(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()

            // 短暂压低 B站/抖音 音量而不暂停视频播放
            audioManager?.requestAudioFocus(focusRequest)

            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 95)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)

            mainHandler.postDelayed({
                try {
                    toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 260)
                } catch (_: Exception) {
                }
            }, 380L)

            mainHandler.postDelayed({
                try {
                    toneGen.release()
                    audioManager?.abandonAudioFocusRequest(focusRequest)
                } catch (_: Exception) {
                }
            }, 950L)
        } catch (_: Exception) {
        }
    }
}

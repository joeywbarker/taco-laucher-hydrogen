package com.pockettaco.salsa

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import android.view.View
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Tactile audio micro-sounds and haptic feedback for console-style navigation.
 * Sounds are synthesized cleanly in memory with zero bundled audio assets.
 */
object Feedback {
    @Volatile var soundsEnabled: Boolean = true
    @Volatile var hapticsEnabled: Boolean = true
    @Volatile var soundPack: String = "classic"

    private val audioExecutor = Executors.newSingleThreadExecutor()

    private const val SAMPLE_RATE = 22050

    // Classic Taco (free)
    private val classicTick: ShortArray by lazy { synthTone(doubleArrayOf(760.0), 16, 0.085) }
    private val classicConfirm: ShortArray by lazy { synthTwoNote(587.33, 880.0, 26, 36, 0.11) }
    private val classicBack: ShortArray by lazy { synthTwoNote(523.25, 349.23, 22, 28, 0.09) }

    // 8-Bit Pulse (Taco Pro)
    private val eightBitTick: ShortArray by lazy { synthSquare(987.77, 14, 0.06) }
    private val eightBitConfirm: ShortArray by lazy { synthSquare(659.25, 22, 0.065) + synthSquare(1318.5, 34, 0.07) }
    private val eightBitBack: ShortArray by lazy { synthSquare(587.33, 18, 0.06) + synthSquare(392.0, 28, 0.055) }

    // Handheld Chime (Taco Pro)
    private val chimeTick: ShortArray by lazy { synthTone(doubleArrayOf(1046.5, 2093.0), 18, 0.07) }
    private val chimeConfirm: ShortArray by lazy { synthTwoNote(783.99, 1567.98, 28, 46, 0.095) }
    private val chimeBack: ShortArray by lazy { synthTwoNote(659.25, 440.0, 22, 32, 0.08) }

    // Soft Cartridge (Taco Pro)
    private val softTick: ShortArray by lazy { synthTone(doubleArrayOf(320.0), 12, 0.08) }
    private val softConfirm: ShortArray by lazy { synthTone(doubleArrayOf(440.0, 660.0), 26, 0.09) }
    private val softBack: ShortArray by lazy { synthTone(doubleArrayOf(280.0, 210.0), 24, 0.08) }

    fun load(settings: Settings) {
        soundsEnabled = settings.uiSounds
        hapticsEnabled = settings.uiHaptics
        soundPack = settings.soundPack
    }

    private fun pack(): String = if (ProBilling.isPro) soundPack else "classic"

    fun tick(view: View?) {
        if (hapticsEnabled) {
            runCatching { view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
        if (soundsEnabled) {
            val pcm = when (pack()) {
                "8bit" -> eightBitTick
                "chime" -> chimeTick
                "soft" -> softTick
                else -> classicTick
            }
            playPcm(pcm)
        }
    }

    fun confirm(view: View?) {
        if (hapticsEnabled) {
            runCatching { view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
        }
        if (soundsEnabled) {
            val pcm = when (pack()) {
                "8bit" -> eightBitConfirm
                "chime" -> chimeConfirm
                "soft" -> softConfirm
                else -> classicConfirm
            }
            playPcm(pcm)
        }
    }

    fun back(view: View?) {
        if (hapticsEnabled) {
            runCatching { view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
        if (soundsEnabled) {
            val pcm = when (pack()) {
                "8bit" -> eightBitBack
                "chime" -> chimeBack
                "soft" -> softBack
                else -> classicBack
            }
            playPcm(pcm)
        }
    }

    private fun playPcm(pcm: ShortArray) {
        runCatching {
            audioExecutor.execute {
                runCatching {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val format = AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(pcm.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    try {
                        track.write(pcm, 0, pcm.size)
                        track.play()
                        Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 12L)
                    } finally {
                        runCatching { track.stop() }
                        track.release()
                    }
                }
            }
        }
    }

    private fun synthTone(freqs: DoubleArray, millis: Int, amp: Double): ShortArray {
        val count = (SAMPLE_RATE * millis / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = sin(PI * i / count)
            var sum = 0.0
            for (f in freqs) sum += sin(2.0 * PI * f * t)
            out[i] = ((sum / freqs.size) * env * amp * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthSquare(freq: Double, millis: Int, amp: Double): ShortArray {
        val count = (SAMPLE_RATE * millis / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = sin(PI * i / count)
            val sq = if (sin(2.0 * PI * freq * t) >= 0.0) 1.0 else -1.0
            out[i] = (sq * env * amp * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthTwoNote(f1: Double, f2: Double, m1: Int, m2: Int, amp: Double): ShortArray {
        val a = synthTone(doubleArrayOf(f1), m1, amp * 0.85)
        val b = synthTone(doubleArrayOf(f2), m2, amp)
        return a + b
    }
}

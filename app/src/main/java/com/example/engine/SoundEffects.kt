package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight synthesized mechanical audio feedback (zero external sound assets, works 100% offline).
 * Produces a crisp metallic quickdraw carabiner gate "CLICK-SNAP" when the rope enters the Schnapper.
 */
object SoundEffects {
    private const val SAMPLE_RATE = 22050
    @Volatile
    private var clickSamples: ShortArray? = null

    private fun getOrBuildCarabinerClick(): ShortArray {
        clickSamples?.let { return it }
        val durationMs = 78
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / SAMPLE_RATE
            // 1) Sharp initial spring-gate detent click (0..18 ms)
            val env1 = exp(-t * 220f)
            val click1 = (
                sin(2.0 * PI * 3150.0 * t) * 0.50 +
                    sin(2.0 * PI * 5420.0 * t) * 0.35 +
                    sin(2.0 * PI * 1480.0 * t) * 0.15
                ) * env1

            // 2) Bright anodized aluminum gate snap-shut ring (16..78 ms)
            val t2 = t - 0.016f
            val snap2 = if (t2 > 0f) {
                val env2 = exp(-t2 * 95f)
                (
                    sin(2.0 * PI * 4280.0 * t2) * 0.55 +
                        sin(2.0 * PI * 6840.0 * t2) * 0.30 +
                        sin(2.0 * PI * 2120.0 * t2) * 0.25
                    ) * env2
            } else 0.0

            val sample = ((click1 * 0.72 + snap2 * 0.92).coerceIn(-1.0, 1.0) * 28000.0).toInt()
            pcm[i] = sample.toShort()
        }
        clickSamples = pcm
        return pcm
    }

    /** Plays the crisp metallic carabiner snap sound asynchronously off the UI/GL thread. */
    fun playCarabinerClick() {
        val pcm = getOrBuildCarabinerClick()
        Thread {
            try {
                val byteSize = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(110L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Audio device unavailable (e.g. headless test runner) — fail silently.
            }
        }.start()
    }
}

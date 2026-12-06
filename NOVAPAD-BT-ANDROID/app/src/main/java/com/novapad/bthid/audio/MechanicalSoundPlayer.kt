package com.novapad.bthid.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes realistic mechanical key switch sounds (tactile click + bottom-out thock
 * on key press, lighter upstroke clack on key release) and plays them with SoundPool.
 */
class MechanicalSoundPlayer(context: Context) {

    private val soundPool: SoundPool
    private var downSoundId: Int = 0
    private var upSoundId: Int = 0
    private var loadedCount = 0

    var enabled: Boolean = true

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) loadedCount++
        }

        try {
            val downFile = File(context.cacheDir, "mech_down.wav")
            val upFile = File(context.cacheDir, "mech_up.wav")
            if (!downFile.exists()) {
                writeWav(downFile, generateSwitchDownSamples())
            }
            if (!upFile.exists()) {
                writeWav(upFile, generateSwitchUpSamples())
            }
            downSoundId = soundPool.load(downFile.absolutePath, 1)
            upSoundId = soundPool.load(upFile.absolutePath, 1)
        } catch (_: Exception) {
        }
    }

    fun playKeyDown(isSpaceOrEnter: Boolean = false) {
        if (!enabled || downSoundId == 0) return
        // Slightly deeper pitch for Space/Enter, subtle pitch variation for natural feel
        val rate = if (isSpaceOrEnter) {
            0.84f + Random.nextFloat() * 0.04f
        } else {
            0.96f + Random.nextFloat() * 0.08f
        }
        soundPool.play(downSoundId, 0.9f, 0.9f, 1, 0, rate)
    }

    fun playKeyUp() {
        if (!enabled || upSoundId == 0) return
        val rate = 0.95f + Random.nextFloat() * 0.1f
        soundPool.play(upSoundId, 0.45f, 0.45f, 0, 0, rate)
    }

    fun release() {
        soundPool.release()
    }

    private fun generateSwitchDownSamples(): ShortArray {
        val sampleRate = 44100
        val durationMs = 28
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        val rng = Random(42)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            // 1) Sharp tactile leaf click (~2400 Hz + noise burst)
            val clickEnv = exp(-t * 420.0)
            val click = (sin(2.0 * PI * 2450.0 * t) * 0.55 + (rng.nextDouble() * 2.0 - 1.0) * 0.45) * clickEnv

            // 2) Bottom-out housing thock (~310 Hz damped body resonance)
            val thockDelay = if (t > 0.0025) t - 0.0025 else 0.0
            val thockEnv = if (t > 0.0025) exp(-thockDelay * 190.0) else 0.0
            val thock = (sin(2.0 * PI * 310.0 * thockDelay) * 0.75 + sin(2.0 * PI * 145.0 * thockDelay) * 0.5) * thockEnv

            val mixed = (click * 0.65 + thock * 0.85).coerceIn(-1.0, 1.0)
            samples[i] = (mixed * 32000.0).toInt().toShort()
        }
        return samples
    }

    private fun generateSwitchUpSamples(): ShortArray {
        val sampleRate = 44100
        val durationMs = 16
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        val rng = Random(99)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 360.0)
            val tone = sin(2.0 * PI * 1650.0 * t) * 0.45 +
                sin(2.0 * PI * 620.0 * t) * 0.35 +
                (rng.nextDouble() * 2.0 - 1.0) * 0.30
            val mixed = (tone * env).coerceIn(-1.0, 1.0)
            samples[i] = (mixed * 24000.0).toInt().toShort()
        }
        return samples
    }

    private fun writeWav(file: File, samples: ShortArray) {
        val sampleRate = 44100
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }

        val dataBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            dataBuf.putShort(s)
        }

        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(dataBuf.array())
        }
    }
}

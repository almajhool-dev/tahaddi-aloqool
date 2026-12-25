package com.tahaddi.aloqool.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.tahaddi.aloqool.data.local.SessionStore
import java.util.concurrent.Executors
import kotlin.math.*
import kotlin.random.Random

/**
 * High-Fidelity Procedural PCM 16-bit Game Audio Synthesizer (Zero APK bloat!).
 * Generates authentic acoustic sound effects for Domino, Ludo, and 8-Ball Billiards
 * directly on a single daemon audio worker thread:
 * - Domino: crisp dual-transient ivory-on-wood tile clack + dry tile draw
 * - Ludo: multi-bounce dice rattle + warm wooden pawn hop + dramatic capture burst
 * - Billiards: intensity-scaled phenolic resin ball click, cushion rail thud, leather cue strike, & deep pocket drop!
 */
class ProceduralGameAudio(private val session: SessionStore) {

    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tahaddi-proc-audio").apply { isDaemon = true }
    }

    // Pre-synthesized PCM buffers cached in RAM (~45 KB total -> 0ms playback latency!)
    private val dominoClackPcm: ShortArray by lazy { synthDominoClack() }
    private val dominoDrawPcm: ShortArray by lazy { synthDominoDraw() }
    private val diceShakePcm: ShortArray by lazy { synthDiceShake() }
    private val ludoHopPcm: ShortArray by lazy { synthLudoHop() }
    private val ludoCapturePcm: ShortArray by lazy { synthLudoCapture() }
    private val poolCuePcm: ShortArray by lazy { synthPoolCueStrike() }
    private val poolBallPcm: ShortArray by lazy { synthPoolBallClick() }
    private val poolRailPcm: ShortArray by lazy { synthPoolRailThud() }
    private val poolPocketPcm: ShortArray by lazy { synthPoolPocketDrop() }

    fun playDominoClack() = playBuffer(dominoClackPcm, 0.92f)
    fun playDominoDraw() = playBuffer(dominoDrawPcm, 0.70f)
    fun playDiceShake() = playBuffer(diceShakePcm, 0.85f)
    fun playLudoHop() = playBuffer(ludoHopPcm, 0.78f)
    fun playLudoCapture() = playBuffer(ludoCapturePcm, 0.95f)
    fun playPoolCueStrike(power: Float = 0.7f) = playBuffer(poolCuePcm, (0.45f + power.coerceIn(0f, 1f) * 0.55f))
    fun playPoolBallHit(intensity: Float = 0.8f) = playBuffer(poolBallPcm, (0.30f + intensity.coerceIn(0f, 1f) * 0.70f))
    fun playPoolRailBounce(intensity: Float = 0.6f) = playBuffer(poolRailPcm, (0.25f + intensity.coerceIn(0f, 1f) * 0.60f))
    fun playPoolPocketDrop() = playBuffer(poolPocketPcm, 0.95f)

    private fun playBuffer(pcm: ShortArray, gain: Float) {
        if (!session.soundEnabled) return
        val clampedGain = gain.coerceIn(0.05f, 1.0f)
        runCatching {
            executor.execute {
                runCatching {
                    val bytes = pcm.size * 2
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
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(bytes.coerceAtLeast(2048))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    track.write(pcm, 0, pcm.size)
                    track.setVolume(clampedGain)
                    track.play()
                    val ms = ((pcm.size * 1000L) / sampleRate) + 45L
                    Thread.sleep(ms.coerceAtMost(480L))
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun release() {
        runCatching { executor.shutdownNow() }
    }

    // --- Acoustic Synthesis Formulas ---
    private fun synthDominoClack(): ShortArray {
        val n = (sampleRate * 0.085).toInt()
        val out = ShortArray(n)
        val rng = Random(11)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            // Crisp ivory impact at t=0 + wooden table resonance micro-bounce at t=0.016s
            val env1 = exp(-t * 95.0)
            val env2 = if (t >= 0.016) exp(-(t - 0.016) * 115.0) * 0.55 else 0.0
            val tone = sin(2.0 * PI * 1450.0 * t) * 0.55 +
                sin(2.0 * PI * 2880.0 * t) * 0.30 +
                sin(2.0 * PI * 520.0 * t) * 0.45 +
                (rng.nextDouble() * 2.0 - 1.0) * 0.35
            val v = (tone * (env1 + env2)).coerceIn(-1.0, 1.0)
            out[i] = (v * 27000.0).toInt().toShort()
        }
        return out
    }

    private fun synthDominoDraw(): ShortArray {
        val n = (sampleRate * 0.075).toInt()
        val out = ShortArray(n)
        val rng = Random(22)
        var prev = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val env = sin(PI * (i.toDouble() / n)) * exp(-t * 14.0)
            val noise = rng.nextDouble() * 2.0 - 1.0
            prev = prev * 0.68 + noise * 0.32
            out[i] = ((prev * env).coerceIn(-1.0, 1.0) * 20000.0).toInt().toShort()
        }
        return out
    }

    private fun synthDiceShake(): ShortArray {
        val n = (sampleRate * 0.24).toInt()
        val out = ShortArray(n)
        val rng = Random(33)
        val hits = listOf(0.0, 0.055, 0.115, 0.165, 0.205)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            var acc = 0.0
            for ((idx, h) in hits.withIndex()) {
                if (t >= h) {
                    val dt = t - h
                    val amp = (1.0 - idx * 0.14) * exp(-dt * 120.0)
                    acc += amp * (sin(2.0 * PI * (1200.0 + idx * 170.0) * dt) * 0.6 + (rng.nextDouble() * 2.0 - 1.0) * 0.45)
                }
            }
            out[i] = (acc.coerceIn(-1.0, 1.0) * 24000.0).toInt().toShort()
        }
        return out
    }

    private fun synthLudoHop(): ShortArray {
        val n = (sampleRate * 0.065).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val freq = 420.0 + 380.0 * (i.toDouble() / n)
            val env = exp(-t * 48.0)
            val s = sin(2.0 * PI * freq * t) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * 23000.0).toInt().toShort()
        }
        return out
    }

    private fun synthLudoCapture(): ShortArray {
        val n = (sampleRate * 0.22).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val f1 = 680.0 - 440.0 * (i.toDouble() / n)
            val env = exp(-t * 14.0)
            val s = (sin(2.0 * PI * f1 * t) * 0.65 + sin(2.0 * PI * (f1 * 1.5) * t) * 0.35) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * 28000.0).toInt().toShort()
        }
        return out
    }

    private fun synthPoolCueStrike(): ShortArray {
        val n = (sampleRate * 0.07).toInt()
        val out = ShortArray(n)
        val rng = Random(44)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 110.0)
            val s = (sin(2.0 * PI * 320.0 * t) * 0.65 + sin(2.0 * PI * 980.0 * t) * 0.25 + (rng.nextDouble() * 2.0 - 1.0) * 0.22) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * 26000.0).toInt().toShort()
        }
        return out
    }

    private fun synthPoolBallClick(): ShortArray {
        val n = (sampleRate * 0.045).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            // High-Q sharp phenolic billiard ball click (~3.4 kHz + 5.8 kHz harmonic)
            val env = exp(-t * 210.0)
            val s = (sin(2.0 * PI * 3400.0 * t) * 0.65 + sin(2.0 * PI * 5800.0 * t) * 0.35) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * 29000.0).toInt().toShort()
        }
        return out
    }

    private fun synthPoolRailThud(): ShortArray {
        val n = (sampleRate * 0.065).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 75.0)
            val s = sin(2.0 * PI * 145.0 * t) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * 24000.0).toInt().toShort()
        }
        return out
    }

    private fun synthPoolPocketDrop(): ShortArray {
        val n = (sampleRate * 0.26).toInt()
        val out = ShortArray(n)
        val rng = Random(55)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val e1 = exp(-t * 26.0)
            val e2 = if (t >= 0.085) exp(-(t - 0.085) * 38.0) * 0.7 else 0.0
            val s = (sin(2.0 * PI * 195.0 * t) * 0.65 + sin(2.0 * PI * 410.0 * t) * 0.25 + (rng.nextDouble() * 2.0 - 1.0) * 0.25) * (e1 + e2)
            out[i] = (s.coerceIn(-1.0, 1.0) * 28000.0).toInt().toShort()
        }
        return out
    }
}

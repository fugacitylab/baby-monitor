package com.babymonitor.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.babymonitor.app.model.LullabyType
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin real-time soothing sound & music-box lullaby synthesizer.
 * Zero external MP3 bloat, seamless infinite loops, gentle ear-safe filtering,
 * and built-in auto-stop sleep timer.
 */
class LullabySynthesizer(
    private val onStoppedByTimer: () -> Unit = {}
) {

    private val sampleRate = 22_050
    private val running = AtomicBoolean(false)
    @Volatile
    private var currentType: LullabyType = LullabyType.NONE
    @Volatile
    private var volume: Float = 0.55f
    @Volatile
    private var stopAtMs: Long = 0L

    private var workerThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun play(type: LullabyType, volumeLevel: Float = volume, timerMinutes: Int = 0) {
        volume = volumeLevel.coerceIn(0.05f, 1f)
        if (type == LullabyType.NONE) {
            stop()
            return
        }
        currentType = type
        stopAtMs = if (timerMinutes > 0) {
            System.currentTimeMillis() + timerMinutes * 60_000L
        } else {
            0L
        }
        audioTrack?.setVolume(volume)
        if (running.compareAndSet(false, true)) {
            startThread()
        }
    }

    fun setVolume(vol: Float) {
        volume = vol.coerceIn(0.05f, 1f)
        runCatching { audioTrack?.setVolume(volume) }
    }

    fun stop() {
        currentType = LullabyType.NONE
        stopAtMs = 0L
        if (!running.compareAndSet(true, false)) return
        workerThread?.interrupt()
        workerThread = null
    }

    private fun startThread() {
        workerThread = Thread({
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.setVolume(volume)
            track.play()
            audioTrack = track

            val chunk = ShortArray(1024)
            var sampleIndex = 0L
            // Pink noise filter state
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var lp = 0.0

            val twinkleNotes = listOf(
                261.63 to 0.55, 261.63 to 0.55, 392.00 to 0.55, 392.00 to 0.55,
                440.00 to 0.55, 440.00 to 0.55, 392.00 to 1.10,
                349.23 to 0.55, 349.23 to 0.55, 329.63 to 0.55, 329.63 to 0.55,
                293.66 to 0.55, 293.66 to 0.55, 261.63 to 1.20,
                392.00 to 0.55, 392.00 to 0.55, 349.23 to 0.55, 349.23 to 0.55,
                329.63 to 0.55, 329.63 to 0.55, 293.66 to 1.10,
                392.00 to 0.55, 392.00 to 0.55, 349.23 to 0.55, 349.23 to 0.55,
                329.63 to 0.55, 329.63 to 0.55, 293.66 to 1.20
            )

            val brahmsNotes = listOf(
                329.63 to 0.42, 329.63 to 0.42, 392.00 to 1.10,
                329.63 to 0.42, 329.63 to 0.42, 392.00 to 1.10,
                329.63 to 0.42, 392.00 to 0.42, 523.25 to 0.72, 493.88 to 0.72,
                440.00 to 0.72, 440.00 to 0.55, 392.00 to 1.05,
                293.66 to 0.42, 329.63 to 0.42, 349.23 to 0.72, 293.66 to 0.72,
                293.66 to 0.42, 329.63 to 0.42, 349.23 to 1.05,
                293.66 to 0.42, 349.23 to 0.42, 493.88 to 0.55, 440.00 to 0.55,
                392.00 to 0.55, 493.88 to 0.55, 523.25 to 1.40
            )

            var melodyIdx = 0
            var noteElapsedSec = 0.0
            var lastType = currentType

            try {
                while (running.get()) {
                    val deadline = stopAtMs
                    if (deadline > 0L && System.currentTimeMillis() >= deadline) {
                        currentType = LullabyType.NONE
                        running.set(false)
                        onStoppedByTimer()
                        break
                    }

                    val type = currentType
                    if (type != lastType) {
                        melodyIdx = 0
                        noteElapsedSec = 0.0
                        lastType = type
                    }

                    for (i in chunk.indices) {
                        val t = sampleIndex.toDouble() / sampleRate.toDouble()
                        val sample = when (type) {
                            LullabyType.WHITE_NOISE -> {
                                val white = Random.nextDouble(-1.0, 1.0)
                                lp = lp * 0.72 + white * 0.28
                                lp * 0.45
                            }
                            LullabyType.PINK_RAIN -> {
                                val white = Random.nextDouble(-1.0, 1.0)
                                b0 = 0.99765 * b0 + white * 0.0990460
                                b1 = 0.96300 * b1 + white * 0.2965164
                                b2 = 0.57000 * b2 + white * 1.0526913
                                val pink = (b0 + b1 + b2 + white * 0.1848) * 0.12
                                pink.coerceIn(-0.8, 0.8)
                            }
                            LullabyType.OCEAN_WAVES -> {
                                val white = Random.nextDouble(-1.0, 1.0)
                                b0 = 0.99765 * b0 + white * 0.0990460
                                b1 = 0.96300 * b1 + white * 0.2965164
                                b2 = 0.57000 * b2 + white * 1.0526913
                                val pink = (b0 + b1 + b2 + white * 0.1848) * 0.11
                                val swell = 0.35 + 0.65 * (0.5 + 0.5 * sin(2.0 * PI * 0.13 * t))
                                (pink * swell).coerceIn(-0.85, 0.85)
                            }
                            LullabyType.WOMB_HEARTBEAT -> {
                                // 68 BPM rhythmic lub-dub + warm low-passed womb hush
                                val beatPeriod = 60.0 / 68.0
                                val phase = t % beatPeriod
                                val lub = if (phase < 0.14) {
                                    sin(2.0 * PI * 58.0 * phase) * exp(-phase * 22.0) * 0.75
                                } else 0.0
                                val dubStart = 0.23
                                val dub = if (phase >= dubStart && phase < dubStart + 0.12) {
                                    val p2 = phase - dubStart
                                    sin(2.0 * PI * 48.0 * p2) * exp(-p2 * 26.0) * 0.52
                                } else 0.0
                                val hush = Random.nextDouble(-1.0, 1.0)
                                lp = lp * 0.94 + hush * 0.06
                                (lub + dub + lp * 0.28).coerceIn(-0.9, 0.9)
                            }
                            LullabyType.TWINKLE, LullabyType.BRAHMS -> {
                                val notes = if (type == LullabyType.TWINKLE) twinkleNotes else brahmsNotes
                                val (freq, dur) = notes[melodyIdx % notes.size]
                                noteElapsedSec += 1.0 / sampleRate
                                if (noteElapsedSec >= dur) {
                                    noteElapsedSec = 0.0
                                    melodyIdx = (melodyIdx + 1) % notes.size
                                }
                                // Soft celesta/music-box envelope
                                val attack = (noteElapsedSec / 0.015).coerceIn(0.0, 1.0)
                                val decay = exp(-noteElapsedSec * 3.6)
                                val env = attack * decay
                                val fundamental = sin(2.0 * PI * freq * noteElapsedSec)
                                val overtone = 0.28 * sin(2.0 * PI * freq * 2.0 * noteElapsedSec) * exp(-noteElapsedSec * 6.0)
                                val shimmer = 0.10 * sin(2.0 * PI * freq * 3.0 * noteElapsedSec) * exp(-noteElapsedSec * 9.0)
                                (fundamental + overtone + shimmer) * env * 0.48
                            }
                            LullabyType.NONE -> 0.0
                        }

                        chunk[i] = (sample * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                        sampleIndex++
                    }

                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
                audioTrack = null
                running.set(false)
            }
        }, "BabyMonitorLullabySynth").apply {
            start()
        }
    }
}

package com.babymonitor.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.babymonitor.app.model.AudioMonitorMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Low-latency 16kHz 16-bit mono PCM playback engine with built-in VOX Smart Gate:
 * - ALWAYS_ON: Continuous live nursery audio
 * - VOX: Stays completely silent (zero background static, lower power) until sound exceeds
 *        voxThresholdDb, then opens smoothly with a 5-second hang timer
 * - MUTED: Silent visual-only mode
 */
class AudioPlaybackEngine(
    private val sampleRate: Int = 16_000,
    private val onActiveStateChanged: ((Boolean) -> Unit)? = null
) {

    private val running = AtomicBoolean(false)

    @Volatile
    var mode: AudioMonitorMode = AudioMonitorMode.ALWAYS_ON

    @Volatile
    var voxThresholdDb: Float = 50f

    @Volatile
    var voxGateOpen: Boolean = false
        private set

    @Volatile
    var temporaryDuckMuted: Boolean = false
        set(value) {
            field = value
            applyEffectiveVolume()
        }

    @Volatile
    var volume: Float = 1.0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyEffectiveVolume()
        }

    private val queue = ArrayBlockingQueue<ByteArray>(24)
    private var audioTrack: AudioTrack? = null
    private var workerThread: Thread? = null
    private var voxOpenUntilMs: Long = 0L

    fun setMonitorMode(newMode: AudioMonitorMode) {
        mode = newMode
        if (newMode != AudioMonitorMode.VOX) {
            voxGateOpen = newMode == AudioMonitorMode.ALWAYS_ON
        }
        applyEffectiveVolume()
    }

    private fun applyEffectiveVolume() {
        val audible = !temporaryDuckMuted && when (mode) {
            AudioMonitorMode.ALWAYS_ON -> true
            AudioMonitorMode.VOX -> voxGateOpen
            AudioMonitorMode.MUTED -> false
        }
        runCatching { audioTrack?.setVolume(if (audible) volume else 0f) }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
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

        audioTrack = track
        applyEffectiveVolume()
        track.play()

        workerThread = Thread({
            var currentlyPlaying = false
            try {
                while (running.get()) {
                    val pcm = queue.poll(350, TimeUnit.MILLISECONDS)
                    if (pcm != null) {
                        val shouldPlay = when {
                            temporaryDuckMuted -> false
                            mode == AudioMonitorMode.MUTED -> false
                            mode == AudioMonitorMode.ALWAYS_ON -> true
                            else -> evaluateVoxGate(pcm)
                        }

                        if (shouldPlay) {
                            if (!currentlyPlaying) {
                                currentlyPlaying = true
                                applyEffectiveVolume()
                                onActiveStateChanged?.invoke(true)
                            }
                            track.write(pcm, 0, pcm.size)
                        } else if (currentlyPlaying) {
                            currentlyPlaying = false
                            applyEffectiveVolume()
                            onActiveStateChanged?.invoke(false)
                        }
                    } else if (currentlyPlaying) {
                        currentlyPlaying = false
                        onActiveStateChanged?.invoke(false)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (currentlyPlaying) onActiveStateChanged?.invoke(false)
                runCatching { track.stop() }
                runCatching { track.release() }
                audioTrack = null
            }
        }, "BabyMonitorAudioPlayback").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun evaluateVoxGate(pcmBytes: ByteArray): Boolean {
        val now = System.currentTimeMillis()
        val samples = pcmBytes.size / 2
        if (samples > 0) {
            val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            var sumSq = 0.0
            for (i in 0 until samples) {
                val s = bb.short.toDouble()
                sumSq += s * s
            }
            val rms = sqrt(sumSq / samples).coerceAtLeast(1.0)
            val db = (20.0 * log10(rms / 32768.0) + 96.0).toFloat()
            if (db >= voxThresholdDb) {
                voxOpenUntilMs = now + 5000L // smooth 5-second hang timer
            }
        }
        val open = now < voxOpenUntilMs
        if (open != voxGateOpen) {
            voxGateOpen = open
            applyEffectiveVolume()
        }
        return open
    }

    fun enqueue(pcmBytes: ByteArray) {
        if (!running.get()) return
        if (!queue.offer(pcmBytes)) {
            queue.poll()
            queue.offer(pcmBytes)
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        queue.clear()
        workerThread?.interrupt()
        workerThread = null
    }
}

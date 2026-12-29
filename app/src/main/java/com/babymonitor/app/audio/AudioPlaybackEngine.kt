package com.babymonitor.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-latency 16kHz 16-bit mono PCM playback engine for:
 * - Hearing baby audio on Parent Unit
 * - Playing parent's talk-back voice on Baby Unit
 */
class AudioPlaybackEngine(
    private val sampleRate: Int = 16_000,
    private val onActiveStateChanged: ((Boolean) -> Unit)? = null
) {

    private val running = AtomicBoolean(false)
    @Volatile
    var muted: Boolean = false
    @Volatile
    var volume: Float = 1.0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            runCatching { audioTrack?.setVolume(if (muted) 0f else field) }
        }

    private val queue = ArrayBlockingQueue<ByteArray>(24)
    private var audioTrack: AudioTrack? = null
    private var workerThread: Thread? = null

    fun setMutedState(isMuted: Boolean) {
        muted = isMuted
        runCatching { audioTrack?.setVolume(if (isMuted) 0f else volume) }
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

        track.setVolume(if (muted) 0f else volume)
        track.play()
        audioTrack = track

        workerThread = Thread({
            var currentlyPlaying = false
            try {
                while (running.get()) {
                    val pcm = queue.poll(350, TimeUnit.MILLISECONDS)
                    if (pcm != null) {
                        if (!currentlyPlaying) {
                            currentlyPlaying = true
                            onActiveStateChanged?.invoke(true)
                        }
                        if (!muted) {
                            track.write(pcm, 0, pcm.size)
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

package com.babymonitor.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Captures 16kHz 16-bit mono PCM audio for:
 * - Nursery mic streaming & dB/cry level metering on Baby Unit
 * - Push-to-Talk voice capture on Parent Unit
 */
class AudioCaptureEngine(
    private val sampleRate: Int = 16_000,
    private val onPcmFrame: (pcmBytes: ByteArray, levelDb: Float) -> Unit
) {

    private val running = AtomicBoolean(false)
    @Volatile
    var muted: Boolean = false

    private var workerThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (!running.compareAndSet(false, true)) return

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (_: Exception) {
            null
        } ?: try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (_: Exception) {
            running.set(false)
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            running.set(false)
            return
        }

        audioRecord = record

        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            }
        }

        workerThread = Thread({
            val samplesPerChunk = 640 // 40ms @ 16kHz -> 1280 bytes
            val shortBuf = ShortArray(samplesPerChunk)
            var smoothedDb = 24f

            try {
                record.startRecording()
                while (running.get()) {
                    val read = record.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    if (muted) {
                        smoothedDb = smoothedDb * 0.85f + 20f * 0.15f
                        continue
                    }

                    // Compute RMS -> calibrated pseudo-dB SPL (20..95 dB range)
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = shortBuf[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                    val rawDb = (20.0 * log10(rms / 32768.0) + 96.0).toFloat().coerceIn(20f, 96f)
                    smoothedDb = smoothedDb * 0.65f + rawDb * 0.35f

                    val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        byteBuf.putShort(shortBuf[i])
                    }
                    onPcmFrame(byteBuf.array(), smoothedDb)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { record.stop() }
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                runCatching { record.release() }
                aec = null
                ns = null
                audioRecord = null
            }
        }, "BabyMonitorAudioCapture").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { audioRecord?.stop() }
        workerThread?.interrupt()
        workerThread = null
    }
}

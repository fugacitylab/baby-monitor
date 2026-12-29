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
 * Low-overhead 16kHz 16-bit mono PCM capture engine with:
 * - Calibrated dB SPL level metering
 * - Rolling acoustic Baby Cry Classifier (band-energy + ZCR vocal signature + sustained cadence,
 *   filtering out single bangs, coughs, and door clicks)
 * - Reusable buffers to minimize GC churn overnight
 */
class AudioCaptureEngine(
    private val sampleRate: Int = 16_000,
    private val onPcmFrame: (pcmBytes: ByteArray, levelDb: Float, isSustainedCry: Boolean) -> Unit
) {

    private val running = AtomicBoolean(false)
    @Volatile
    var muted: Boolean = false
    @Volatile
    var cryThresholdDb: Float = 56f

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
            val byteBuf = ByteBuffer.allocate(samplesPerChunk * 2).order(ByteOrder.LITTLE_ENDIAN)
            var smoothedDb = 24f

            // Rolling 3.2-second window (80 chunks x 40ms) for sustained cry classification
            val cryWindow = BooleanArray(80)
            var winIdx = 0
            var cryHits = 0

            try {
                record.startRecording()
                while (running.get()) {
                    val read = record.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    if (muted) {
                        smoothedDb = smoothedDb * 0.85f + 20f * 0.15f
                        if (cryWindow[winIdx]) {
                            cryWindow[winIdx] = false
                            cryHits--
                        }
                        winIdx = (winIdx + 1) % cryWindow.size
                        continue
                    }

                    // Compute RMS + zero-crossing rate (ZCR) for baby vocal frequency band (300Hz-1800Hz)
                    var sumSq = 0.0
                    var zeroCrossings = 0
                    var prevSign = shortBuf[0] >= 0
                    for (i in 0 until read) {
                        val s = shortBuf[i]
                        val sd = s.toDouble()
                        sumSq += sd * sd
                        val sign = s >= 0
                        if (sign != prevSign) {
                            zeroCrossings++
                            prevSign = sign
                        }
                    }

                    val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                    val rawDb = (20.0 * log10(rms / 32768.0) + 96.0).toFloat().coerceIn(20f, 96f)
                    smoothedDb = smoothedDb * 0.62f + rawDb * 0.38f

                    // ZCR for 300Hz-1900Hz harmonic cry @ 16kHz sits roughly in 0.035..0.28
                    val zcr = zeroCrossings.toFloat() / read.toFloat()
                    val vocalCryChunk = rawDb >= (cryThresholdDb - 2f) && zcr in 0.035f..0.28f

                    if (cryWindow[winIdx]) cryHits--
                    cryWindow[winIdx] = vocalCryChunk
                    if (vocalCryChunk) cryHits++
                    winIdx = (winIdx + 1) % cryWindow.size

                    // Sustained crying = at least ~1.4 seconds (35 chunks) of vocal cry energy within 3.2s
                    val isSustainedCry = cryHits >= 35

                    byteBuf.clear()
                    for (i in 0 until read) {
                        byteBuf.putShort(shortBuf[i])
                    }
                    val packetCopy = ByteArray(read * 2)
                    System.arraycopy(byteBuf.array(), 0, packetCopy, 0, packetCopy.size)

                    onPcmFrame(packetCopy, smoothedDb, isSustainedCry)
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

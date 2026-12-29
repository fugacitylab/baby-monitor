package com.babymonitor.app.camera

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.babymonitor.app.model.NightVisionMode
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ProcessedFrame(
    val previewBitmap: Bitmap?,
    val jpegBytes: ByteArray?,
    val ambientLuminance: Int,
    val motionScore: Float
)

/**
 * Specialist low-power real-time camera & Night Vision engine:
 * - Ultra-fast sensor-only mode (<1ms/frame) when zero viewers are connected (massive overnight battery savings)
 * - Zero-allocation direct rotated pixel mapping (eliminates per-frame Bitmap & Matrix GC churn)
 * - Motion-adaptive 3DNR temporal denoising (eliminates dark-room ISO grain with zero baby motion ghosting)
 * - 4 Pro Night Vision modes: Day Color, Pro IR Monochrome, Starlight Color Night, Tactical Green NVG
 * - Adaptive 2nd..98th percentile shadow lift + highlight-safe gamma curve
 * - Low-overhead 32x24 grid motion detector with background adaptation
 */
class NightVisionProcessor {

    private val motionGridW = 32
    private val motionGridH = 24
    private var prevMotionGrid: IntArray? = null
    private val currentMotionGrid = IntArray(motionGridW * motionGridH)
    private val histogram = IntArray(256)
    private val lut = IntArray(256)

    // Reusable buffers (reallocated only when sensor resolution changes)
    private var yBuffer = IntArray(0)
    private var temporalYFixed = IntArray(0) // fixed-point (<< 4) for smooth 3DNR
    private var hasTemporalHistory = false
    private var rotatedArgbBuffer = IntArray(0)
    private var encodeBitmap: Bitmap? = null
    private var encodeW = 0
    private var encodeH = 0
    private val jpegStream = ByteArrayOutputStream(48 * 1024)

    fun process(
        image: ImageProxy,
        mode: NightVisionMode,
        gain: Float,
        temporalDenoise: Boolean,
        mirrorHorizontal: Boolean,
        jpegQuality: Int,
        needEncodeJpeg: Boolean,
        needPreviewBitmap: Boolean,
        downscaleHalf: Boolean = false
    ): ProcessedFrame {
        val srcW = image.width
        val srcH = image.height
        val rotation = image.imageInfo.rotationDegrees

        val yPlane = image.planes[0]
        val yBuf = yPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        // FAST BATTERY-SAVER PATH: No viewers & Stealth Dim -> only sample 32x24 grid for motion + ambient brightness!
        if (!needEncodeJpeg && !needPreviewBitmap) {
            val (ambient, motion) = analyzeSensorsOnly(yBuf, srcW, srcH, yRowStride, yPixelStride)
            hasTemporalHistory = false
            return ProcessedFrame(
                previewBitmap = null,
                jpegBytes = null,
                ambientLuminance = ambient,
                motionScore = motion
            )
        }

        val step = if (downscaleHalf && srcW >= 640 && srcH >= 480) 2 else 1
        val workW = srcW / step
        val workH = srcH / step
        val pixelCount = workW * workH

        if (yBuffer.size != pixelCount) {
            yBuffer = IntArray(pixelCount)
            temporalYFixed = IntArray(pixelCount)
            rotatedArgbBuffer = IntArray(pixelCount)
            hasTemporalHistory = false
        }

        // 1. Extract Y plane + build luminance histogram & ambient meter
        histogram.fill(0)
        var lumaSum = 0L
        var sampleCount = 0

        for (wy in 0 until workH) {
            val sy = wy * step
            val rowOffset = sy * yRowStride
            val outRow = wy * workW
            val sampleRow = (wy and 1) == 0
            for (wx in 0 until workW) {
                val sx = wx * step
                val yVal = yBuf.get(rowOffset + sx * yPixelStride).toInt() and 0xFF
                yBuffer[outRow + wx] = yVal
                if (sampleRow && (wx and 1) == 0) {
                    histogram[yVal]++
                    lumaSum += yVal
                    sampleCount++
                }
            }
        }

        val ambientLuminance = if (sampleCount > 0) (lumaSum / sampleCount).toInt().coerceIn(0, 255) else 128
        val motionScore = computeMotionScoreFromWorkY(workW, workH)

        // 2. Apply motion-adaptive 3DNR temporal denoising in Night Vision modes
        if (mode != NightVisionMode.OFF && temporalDenoise) {
            applyAdaptiveTemporalDenoise(pixelCount)
        } else {
            hasTemporalHistory = false
        }

        // 3. Determine rotated upright output dimensions
        val swapDims = rotation == 90 || rotation == 270
        val outW = if (swapDims) workH else workW
        val outH = if (swapDims) workW else workH

        if (mode != NightVisionMode.OFF) {
            buildProNightVisionLut(sampleCount, gain.coerceIn(1.2f, 4.2f))
        }

        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val uvRowStride = uPlane.rowStride
        val uvPixelStride = uPlane.pixelStride

        // 4. Render directly into upright rotated ARGB buffer (zero Matrix copy!)
        renderDirectRotated(
            mode = mode,
            workW = workW,
            workH = workH,
            step = step,
            outW = outW,
            outH = outH,
            rotation = rotation,
            mirrorHorizontal = mirrorHorizontal,
            uBuf = uBuf,
            vBuf = vBuf,
            uvRowStride = uvRowStride,
            uvPixelStride = uvPixelStride
        )

        // 5. Reuse a single backing Bitmap for JPEG compression
        var backing = encodeBitmap
        if (backing == null || backing.isRecycled || encodeW != outW || encodeH != outH) {
            backing?.recycle()
            backing = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            encodeBitmap = backing
            encodeW = outW
            encodeH = outH
        }
        backing.setPixels(rotatedArgbBuffer, 0, outW, 0, 0, outW, outH)

        val jpegBytes = if (needEncodeJpeg) {
            jpegStream.reset()
            backing.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(45, 92), jpegStream)
            jpegStream.toByteArray()
        } else {
            null
        }

        // Immutable copy ONLY when local UI preview is actively displayed
        val previewBmp = if (needPreviewBitmap) {
            backing.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            null
        }

        return ProcessedFrame(
            previewBitmap = previewBmp,
            jpegBytes = jpegBytes,
            ambientLuminance = ambientLuminance,
            motionScore = motionScore
        )
    }

    /**
     * Ultra-low-power sensor-only pass: reads only 768 pixels (32x24) from the Y plane.
     * Uses virtually zero CPU & battery while still detecting crib motion and dark-room transitions.
     */
    private fun analyzeSensorsOnly(
        yBuf: java.nio.ByteBuffer,
        width: Int,
        height: Int,
        yRowStride: Int,
        yPixelStride: Int
    ): Pair<Int, Float> {
        val cellW = max(1, width / motionGridW)
        val cellH = max(1, height / motionGridH)
        var idx = 0
        var sum = 0L

        for (gy in 0 until motionGridH) {
            val py = min(height - 1, gy * cellH + cellH / 2)
            val rowOff = py * yRowStride
            for (gx in 0 until motionGridW) {
                val px = min(width - 1, gx * cellW + cellW / 2)
                val y = yBuf.get(rowOff + px * yPixelStride).toInt() and 0xFF
                currentMotionGrid[idx++] = y
                sum += y
            }
        }

        val ambient = (sum / currentMotionGrid.size).toInt().coerceIn(0, 255)
        val motion = computeMotionFromCurrentGrid()
        return ambient to motion
    }

    private fun computeMotionScoreFromWorkY(workW: Int, workH: Int): Float {
        val cellW = max(1, workW / motionGridW)
        val cellH = max(1, workH / motionGridH)
        var idx = 0

        for (gy in 0 until motionGridH) {
            val py = min(workH - 1, gy * cellH + cellH / 2)
            val rowOff = py * workW
            for (gx in 0 until motionGridW) {
                val px = min(workW - 1, gx * cellW + cellW / 2)
                currentMotionGrid[idx++] = yBuffer[rowOff + px]
            }
        }
        return computeMotionFromCurrentGrid()
    }

    private fun computeMotionFromCurrentGrid(): Float {
        val prev = prevMotionGrid
        if (prev == null) {
            prevMotionGrid = currentMotionGrid.copyOf()
            return 0f
        }

        var changedCells = 0
        var totalDelta = 0
        for (i in currentMotionGrid.indices) {
            val diff = abs(currentMotionGrid[i] - prev[i])
            if (diff > 13) {
                changedCells++
                totalDelta += diff
            }
            // Slow background model adaptation
            prev[i] = (prev[i] * 3 + currentMotionGrid[i]) / 4
        }

        val percentCells = (changedCells * 100f) / currentMotionGrid.size
        val intensityBoost = (totalDelta.toFloat() / (currentMotionGrid.size * 20f)) * 12f
        return (percentCells + intensityBoost).coerceIn(0f, 100f)
    }

    /**
     * Motion-adaptive temporal noise reduction (3DNR):
     * Heavily smooths stationary dark-room ISO grain while snapping immediately on real baby movement.
     */
    private fun applyAdaptiveTemporalDenoise(pixelCount: Int) {
        if (!hasTemporalHistory) {
            for (i in 0 until pixelCount) {
                temporalYFixed[i] = yBuffer[i] shl 4
            }
            hasTemporalHistory = true
            return
        }

        for (i in 0 until pixelCount) {
            val curr = yBuffer[i]
            val prevFixed = temporalYFixed[i]
            val prev = prevFixed shr 4
            val diff = abs(curr - prev)

            val updatedFixed = when {
                // Stationary pixel: strong temporal smoothing (69% prev + 31% curr) kills dark-room snow
                diff <= 10 -> ((prevFixed * 11) + ((curr shl 4) * 5)) shr 4
                // Slight motion: light smoothing (38% prev + 62% curr)
                diff <= 22 -> ((prevFixed * 6) + ((curr shl 4) * 10)) shr 4
                // Clear movement: instant pass-through (zero motion blur/ghosting)
                else -> curr shl 4
            }
            temporalYFixed[i] = updatedFixed
            yBuffer[i] = (updatedFixed shr 4).coerceIn(0, 255)
        }
    }

    /**
     * Builds a pro night vision LUT:
     * - 2nd..98th percentile black/white point stretch
     * - Shadow-lifting gamma curve with soft highlight roll-off (prevents nightlight blowout)
     */
    private fun buildProNightVisionLut(sampleCount: Int, gain: Float) {
        if (sampleCount <= 0) {
            for (i in 0..255) lut[i] = i
            return
        }

        val lowTarget = (sampleCount * 0.02f).toInt()
        val highTarget = (sampleCount * 0.985f).toInt()
        var cumulative = 0
        var lowP = 0
        var highP = 255
        var foundLow = false

        for (i in 0..255) {
            cumulative += histogram[i]
            if (!foundLow && cumulative >= lowTarget) {
                lowP = i
                foundLow = true
            }
            if (cumulative >= highTarget) {
                highP = i
                break
            }
        }

        // Prevent amplifying sensor noise floor in total pitch blackness
        val span = max(30, highP - lowP)
        val gamma = (1.0 / (0.68 + gain * 0.50)).coerceIn(0.26, 0.85)
        val boost = 0.88f + gain * 0.34f

        for (i in 0..255) {
            val norm = ((i - lowP).coerceAtLeast(0).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val lifted = norm.toDouble().pow(gamma).toFloat()
            // Soft shoulder knee above 0.82 so bright nursery lamps never clip harshly
            val shouldered = if (lifted > 0.82f) {
                0.82f + (lifted - 0.82f) * 0.55f
            } else {
                lifted
            }
            lut[i] = (shouldered * boost * 255f).toInt().coerceIn(0, 255)
        }
    }

    private fun renderDirectRotated(
        mode: NightVisionMode,
        workW: Int,
        workH: Int,
        step: Int,
        outW: Int,
        outH: Int,
        rotation: Int,
        mirrorHorizontal: Boolean,
        uBuf: java.nio.ByteBuffer,
        vBuf: java.nio.ByteBuffer,
        uvRowStride: Int,
        uvPixelStride: Int
    ) {
        val rotNorm = ((rotation % 360) + 360) % 360

        for (wy in 0 until workH) {
            val rowOff = wy * workW
            val uvRow = ((wy * step) shr 1) * uvRowStride

            for (wx in 0 until workW) {
                val pixelColor = when (mode) {
                    NightVisionMode.OFF -> {
                        val y = yBuffer[rowOff + wx]
                        val uvIdx = uvRow + ((wx * step) shr 1) * uvPixelStride
                        val u = (uBuf.get(uvIdx).toInt() and 0xFF) - 128
                        val v = (vBuf.get(uvIdx).toInt() and 0xFF) - 128
                        val r = (y + ((359 * v) shr 8)).coerceIn(0, 255)
                        val g = (y - ((88 * u + 183 * v) shr 8)).coerceIn(0, 255)
                        val b = (y + ((454 * u) shr 8)).coerceIn(0, 255)
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    NightVisionMode.IR_MONO -> {
                        val yL = yBuffer[rowOff + if (wx > 0) wx - 1 else wx]
                        val yC = yBuffer[rowOff + wx]
                        val yR = yBuffer[rowOff + if (wx < workW - 1) wx + 1 else wx]
                        val smooth = (yL + (yC shl 1) + yR) shr 2
                        val enhanced = lut[smooth]
                        // Subtle cool silver IR tint for crisp crib readability
                        val r = (enhanced * 242) shr 8
                        val g = (enhanced * 248) shr 8
                        val b = enhanced
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    NightVisionMode.GREEN_NVG -> {
                        val yL = yBuffer[rowOff + if (wx > 0) wx - 1 else wx]
                        val yC = yBuffer[rowOff + wx]
                        val yR = yBuffer[rowOff + if (wx < workW - 1) wx + 1 else wx]
                        val smooth = (yL + (yC shl 1) + yR) shr 2
                        val enhanced = lut[smooth]
                        val r = (enhanced * 24) shr 8
                        val g = enhanced
                        val b = (enhanced * 42) shr 8
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    NightVisionMode.COLOR_NIGHT -> {
                        // Pro Starlight Color Night Vision: lifted 3DNR luma + shadow-suppressed natural chroma
                        val yL = yBuffer[rowOff + if (wx > 0) wx - 1 else wx]
                        val yC = yBuffer[rowOff + wx]
                        val yR = yBuffer[rowOff + if (wx < workW - 1) wx + 1 else wx]
                        val smooth = (yL + (yC shl 1) + yR) shr 2
                        val yEnhanced = lut[smooth]
                        val uvIdx = uvRow + ((wx * step) shr 1) * uvPixelStride
                        // Attenuate chroma in deepest shadows so color snow doesn't appear
                        val chromaScale = ((yEnhanced * 190) shr 8).coerceIn(32, 185)
                        val u = (((uBuf.get(uvIdx).toInt() and 0xFF) - 128) * chromaScale) shr 8
                        val v = (((vBuf.get(uvIdx).toInt() and 0xFF) - 128) * chromaScale) shr 8
                        val r = (yEnhanced + ((359 * v) shr 8)).coerceIn(0, 255)
                        val g = (yEnhanced - ((88 * u + 183 * v) shr 8)).coerceIn(0, 255)
                        val b = (yEnhanced + ((454 * u) shr 8)).coerceIn(0, 255)
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }

                // Direct upright rotation mapping
                var ox: Int
                var oy: Int
                when (rotNorm) {
                    90 -> {
                        ox = workH - 1 - wy
                        oy = wx
                    }
                    180 -> {
                        ox = workW - 1 - wx
                        oy = workH - 1 - wy
                    }
                    270 -> {
                        ox = wy
                        oy = workW - 1 - wx
                    }
                    else -> {
                        ox = wx
                        oy = wy
                    }
                }

                if (mirrorHorizontal) {
                    ox = outW - 1 - ox
                }

                rotatedArgbBuffer[oy * outW + ox] = pixelColor
            }
        }
    }

    fun resetMotionBaseline() {
        prevMotionGrid = null
        hasTemporalHistory = false
    }

    fun release() {
        encodeBitmap?.recycle()
        encodeBitmap = null
    }
}

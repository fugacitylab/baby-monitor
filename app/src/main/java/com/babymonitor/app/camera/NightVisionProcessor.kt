package com.babymonitor.app.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.babymonitor.app.model.NightVisionMode
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ProcessedFrame(
    val bitmap: Bitmap,
    val jpegBytes: ByteArray,
    val ambientLuminance: Int,
    val motionScore: Float
)

/**
 * High-speed real-time camera frame processor supporting:
 * - True software + exposure-assisted Night Vision (adaptive luminance stretch, gamma LUT,
 *   low-light noise smoothing, IR Monochrome & Green NVG tone maps)
 * - Ambient brightness measurement for Auto Night Vision switching
 * - Low-overhead 32x24 grid Motion Detection
 */
class NightVisionProcessor {

    private var prevMotionGrid: IntArray? = null
    private val motionGridW = 32
    private val motionGridH = 24
    private val currentMotionGrid = IntArray(motionGridW * motionGridH)
    private val histogram = IntArray(256)
    private val lut = IntArray(256)

    // Reusable pixel buffer to minimize GC pauses on older Android devices
    private var argbBuffer = IntArray(0)
    private var yBuffer = IntArray(0)
    private val jpegStream = ByteArrayOutputStream(48 * 1024)

    fun process(
        image: ImageProxy,
        mode: NightVisionMode,
        gain: Float,
        mirrorHorizontal: Boolean,
        jpegQuality: Int = 72
    ): ProcessedFrame {
        val width = image.width
        val height = image.height
        val rotation = image.imageInfo.rotationDegrees

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uvRowStride = uPlane.rowStride
        val uvPixelStride = uPlane.pixelStride

        val pixelCount = width * height
        if (argbBuffer.size != pixelCount) {
            argbBuffer = IntArray(pixelCount)
            yBuffer = IntArray(pixelCount)
        }

        // 1. Extract Y plane + compute luminance histogram & ambient brightness
        histogram.fill(0)
        var lumaSum = 0L
        var sampleCount = 0

        for (row in 0 until height) {
            val rowOffset = row * yRowStride
            val outRow = row * width
            for (col in 0 until width) {
                val yVal = yBuf.get(rowOffset + col * yPixelStride).toInt() and 0xFF
                yBuffer[outRow + col] = yVal
                if ((row and 1) == 0 && (col and 1) == 0) {
                    histogram[yVal]++
                    lumaSum += yVal
                    sampleCount++
                }
            }
        }

        val ambientLuminance = if (sampleCount > 0) (lumaSum / sampleCount).toInt().coerceIn(0, 255) else 128

        // 2. Compute 32x24 downsampled grid motion score (0..100%)
        val motionScore = computeMotionScore(width, height)

        // 3. Render pixels according to NightVisionMode
        if (mode == NightVisionMode.OFF) {
            renderStandardColor(
                width, height,
                uBuf, vBuf, uvRowStride, uvPixelStride
            )
        } else {
            buildAdaptiveNightVisionLut(sampleCount, gain.coerceIn(1.2f, 4.5f))
            renderNightVision(width, height, mode)
        }

        // 4. Create upright Bitmap (applying rotation + optional front mirror)
        val rawBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        rawBitmap.setPixels(argbBuffer, 0, width, 0, 0, width, height)

        val finalBitmap = if (rotation != 0 || mirrorHorizontal) {
            val matrix = Matrix().apply {
                if (rotation != 0) postRotate(rotation.toFloat())
                if (mirrorHorizontal) postScale(-1f, 1f)
            }
            val transformed = Bitmap.createBitmap(rawBitmap, 0, 0, width, height, matrix, false)
            rawBitmap.recycle()
            transformed
        } else {
            rawBitmap
        }

        // 5. Compress to JPEG for low-latency Wi-Fi streaming
        jpegStream.reset()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jpegStream)
        val jpegBytes = jpegStream.toByteArray()

        return ProcessedFrame(
            bitmap = finalBitmap,
            jpegBytes = jpegBytes,
            ambientLuminance = ambientLuminance,
            motionScore = motionScore
        )
    }

    private fun computeMotionScore(width: Int, height: Int): Float {
        val cellW = max(1, width / motionGridW)
        val cellH = max(1, height / motionGridH)
        var idx = 0

        for (gy in 0 until motionGridH) {
            val py = min(height - 1, gy * cellH + cellH / 2)
            val rowOff = py * width
            for (gx in 0 until motionGridW) {
                val px = min(width - 1, gx * cellW + cellW / 2)
                currentMotionGrid[idx++] = yBuffer[rowOff + px]
            }
        }

        val prev = prevMotionGrid
        if (prev == null) {
            prevMotionGrid = currentMotionGrid.copyOf()
            return 0f
        }

        var changedCells = 0
        var totalDelta = 0
        for (i in currentMotionGrid.indices) {
            val diff = abs(currentMotionGrid[i] - prev[i])
            if (diff > 14) {
                changedCells++
                totalDelta += diff
            }
            // Exponential moving background adaptation so slow lighting changes don't false-trigger
            prev[i] = (prev[i] * 3 + currentMotionGrid[i]) / 4
        }

        val percentCells = (changedCells * 100f) / currentMotionGrid.size
        val intensityBoost = (totalDelta.toFloat() / (currentMotionGrid.size * 20f)) * 12f
        return (percentCells + intensityBoost).coerceIn(0f, 100f)
    }

    /**
     * Builds an adaptive 256-entry lookup table combining:
     * - 2nd..98th percentile dynamic range contrast stretch (pulls shadows out of near-dark rooms)
     * - Non-linear gamma boost (reveals crib details without blowing out bright spots)
     * - User-configurable night gain multiplier
     */
    private fun buildAdaptiveNightVisionLut(sampleCount: Int, gain: Float) {
        if (sampleCount <= 0) {
            for (i in 0..255) lut[i] = i
            return
        }

        val lowTarget = (sampleCount * 0.02f).toInt()
        val highTarget = (sampleCount * 0.98f).toInt()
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

        // Keep minimum span so pitch-black frames don't amplify pure sensor noise to snow
        val span = max(28, highP - lowP)
        val gamma = (1.0 / (0.65 + gain * 0.48)).coerceIn(0.28, 0.85)
        val boost = (0.85f + gain * 0.35f)

        for (i in 0..255) {
            val stretched = ((i - lowP).coerceAtLeast(0).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val gammaCorrected = stretched.toDouble().pow(gamma).toFloat()
            val gained = (gammaCorrected * boost * 255f).toInt().coerceIn(0, 255)
            lut[i] = gained
        }
    }

    private fun renderNightVision(width: Int, height: Int, mode: NightVisionMode) {
        val isGreen = mode == NightVisionMode.GREEN_NVG
        for (row in 0 until height) {
            val rowOff = row * width
            for (col in 0 until width) {
                // Fast 3-tap horizontal spatial smoothing reduces low-light ISO grain cleanly
                val yLeft = yBuffer[rowOff + if (col > 0) col - 1 else col]
                val yCenter = yBuffer[rowOff + col]
                val yRight = yBuffer[rowOff + if (col < width - 1) col + 1 else col]
                val smoothedY = (yLeft + (yCenter shl 1) + yRight) shr 2

                val enhanced = lut[smoothedY]
                argbBuffer[rowOff + col] = if (isGreen) {
                    // Authentic phosphor-green NVG tone mapping
                    val r = (enhanced * 22) shr 8
                    val g = enhanced
                    val b = (enhanced * 38) shr 8
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    // Crisp cool-tinted IR monochrome baby monitor look
                    val r = (enhanced * 244) shr 8
                    val g = (enhanced * 248) shr 8
                    val b = enhanced
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    private fun renderStandardColor(
        width: Int,
        height: Int,
        uBuf: java.nio.ByteBuffer,
        vBuf: java.nio.ByteBuffer,
        uvRowStride: Int,
        uvPixelStride: Int
    ) {
        for (row in 0 until height) {
            val outRow = row * width
            val uvRow = (row shr 1) * uvRowStride
            for (col in 0 until width) {
                val y = yBuffer[outRow + col]
                val uvIdx = uvRow + (col shr 1) * uvPixelStride
                val u = (uBuf.get(uvIdx).toInt() and 0xFF) - 128
                val v = (vBuf.get(uvIdx).toInt() and 0xFF) - 128

                // Fast integer BT.601 YUV -> RGB
                val r = (y + ((359 * v) shr 8)).coerceIn(0, 255)
                val g = (y - ((88 * u + 183 * v) shr 8)).coerceIn(0, 255)
                val b = (y + ((454 * u) shr 8)).coerceIn(0, 255)
                argbBuffer[outRow + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    fun resetMotionBaseline() {
        prevMotionGrid = null
    }
}

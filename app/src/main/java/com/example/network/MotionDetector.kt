package com.example.network

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Lightweight client-side motion detector running on decoded video frames.
 * Downsamples frames to a 48x27 grayscale grid and measures frame-to-frame luma delta.
 */
class MotionDetector {
    private val gridW = 48
    private val gridH = 27
    private var previousLuma: IntArray? = null

    fun reset() {
        previousLuma = null
    }

    /**
     * @param sensitivity 0.1 (least sensitive) .. 0.95 (most sensitive)
     * @return pair of (motionDetected, normalizedDeltaPercent 0..100)
     */
    fun analyze(bitmap: Bitmap, sensitivity: Float): Pair<Boolean, Float> {
        val scaled = Bitmap.createScaledBitmap(bitmap, gridW, gridH, false)
        val pixels = IntArray(gridW * gridH)
        scaled.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
        if (scaled !== bitmap) scaled.recycle()

        val current = IntArray(pixels.size) { idx ->
            val p = pixels[idx]
            (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
        }

        val prev = previousLuma
        previousLuma = current
        if (prev == null || prev.size != current.size) {
            return false to 0f
        }

        // Map sensitivity (0.1..0.95) to pixel delta threshold and changed-block ratio
        val pixelThreshold = (42 - (sensitivity * 30f)).toInt().coerceIn(10, 40)
        var changedCount = 0
        for (i in current.indices) {
            if (abs(current[i] - prev[i]) >= pixelThreshold) {
                changedCount++
            }
        }
        val percent = (changedCount.toFloat() / current.size.toFloat()) * 100f
        val triggerPercent = ((1f - sensitivity) * 16f).coerceIn(1.5f, 18f)
        return (percent >= triggerPercent) to percent
    }
}

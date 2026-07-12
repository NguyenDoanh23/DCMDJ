package com.dcmdj.app.ui.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Builds a Bitmap from pre-computed waveform data (ARGB color pixels + amplitude).
 *
 * WeDJ/rekordbox style:
 *  - Bars are symmetric around a vertical center line within each deck half
 *  - Creates the classic "oscilloscope" look seen in professional DJ apps
 *  - Bars extend both up and down from center, height proportional to amplitude
 *
 * The bitmap represents the ENTIRE track — one pixel column per waveform bucket.
 * At runtime, only a portion (window) is drawn via srcRect/dstRect scrolling.
 *
 * Bitmap width = resolution (4096 default), height = requested render height.
 */
object WaveformBitmapBuilder {

    /**
     * Build a full-track waveform bitmap — WeDJ center-symmetric style.
     *
     * Visual: bars grow symmetrically from center line (up + down),
     * creating the classic DJ waveform look matching the reference screenshot.
     *
     * @param colorPixels  IntArray of ARGB colours (from native analyzer), length = resolution
     * @param amplitude    FloatArray [0,1] per column, length = resolution
     * @param width        Bitmap width in pixels (= resolution)
     * @param height       Bitmap height in pixels (= view height)
     * @param flipped      If true, Deck B style (same visual, just for cache key differentiation)
     */
    fun build(
        colorPixels: IntArray,
        amplitude: FloatArray,
        width: Int,
        height: Int,
        flipped: Boolean = false
    ): Bitmap {
        require(colorPixels.size == amplitude.size) {
            "colorPixels and amplitude must have same length"
        }
        val resolution = colorPixels.size
        val bitmapW = width.coerceAtLeast(resolution)
        val bitmap = Bitmap.createBitmap(bitmapW, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            strokeWidth = 1.5f
            strokeCap = Paint.Cap.ROUND
            isAntiAlias = false  // speed > quality for waveform bars
        }

        val scaleX = bitmapW.toFloat() / resolution
        val centerY = height * 0.5f
        // Max bar extends 85% of half-height in each direction
        val maxHalfBarH = height * 0.42f

        for (col in 0 until resolution) {
            val amp = amplitude[col].coerceIn(0f, 1f)
            val halfBarH = (amp * maxHalfBarH).coerceAtLeast(0.5f)
            val x = col * scaleX

            paint.color = colorPixels[col]

            // Symmetric bars: extend both up and down from center
            canvas.drawLine(x, centerY - halfBarH, x, centerY + halfBarH, paint)
        }

        return bitmap
    }

    /**
     * Build mini waveform bitmap (full track overview, simpler colours).
     *
     * @param colorPixels  ARGB per column
     * @param amplitude    [0,1] per column
     * @param width        Output bitmap width
     * @param height       Output bitmap height
     */
    fun buildMini(
        colorPixels: IntArray,
        amplitude: FloatArray,
        width: Int,
        height: Int
    ): Bitmap {
        val resolution = colorPixels.size
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            strokeWidth = 1.2f
            strokeCap = Paint.Cap.ROUND
            isAntiAlias = false
        }

        val scaleX = width.toFloat() / resolution
        val midY = height / 2f
        val maxBarH = midY * 0.9f

        for (col in 0 until resolution) {
            val amp = amplitude[col].coerceIn(0f, 1f)
            val barH = (amp * maxBarH).coerceAtLeast(0.5f)
            val x = col * scaleX

            paint.color = colorPixels[col]

            // Symmetric around centre
            canvas.drawLine(x, midY - barH, x, midY + barH, paint)
        }

        return bitmap
    }
}

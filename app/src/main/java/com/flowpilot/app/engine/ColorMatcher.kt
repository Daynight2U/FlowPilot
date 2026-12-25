package com.flowpilot.app.engine

import android.graphics.Bitmap
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.NormalizedRect
import kotlin.math.abs

object ColorMatcher {

    fun parseHexColor(hex: String): Int? {
        val cleaned = hex.trim().removePrefix("#")
        return when (cleaned.length) {
            6 -> cleaned.toIntOrNull(16)?.or(0xFF000000.toInt())
            8 -> cleaned.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    fun formatHexColor(argb: Int): String =
        String.format("#%06X", argb and 0x00FFFFFF)

    fun isColorSimilar(c1: Int, c2: Int, tolerance: Int): Boolean {
        val dr = abs(((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF))
        val dg = abs(((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF))
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return dr <= tolerance && dg <= tolerance && db <= tolerance
    }

    fun findColorInPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        targetRgb: Int,
        tolerance: Int,
        minMatchPixels: Int,
        roi: NormalizedRect?,
        stride: Int = 2
    ): MatchHit? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val safeStride = stride.coerceAtLeast(1)
        val safeTolerance = tolerance.coerceIn(0, 255)
        val required = minMatchPixels.coerceAtLeast(1)

        val startX = ((roi?.left ?: 0f).coerceIn(0f, 1f) * width).toInt()
        val endX = ((roi?.right ?: 1f).coerceIn(0f, 1f) * width).toInt().coerceAtMost(width)
        val startY = ((roi?.top ?: 0f).coerceIn(0f, 1f) * height).toInt()
        val endY = ((roi?.bottom ?: 1f).coerceIn(0f, 1f) * height).toInt().coerceAtMost(height)
        if (endX <= startX || endY <= startY) return null

        var count = 0
        var sumX = 0L
        var sumY = 0L
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE

        var y = startY
        while (y < endY) {
            val rowOffset = y * width
            var x = startX
            while (x < endX) {
                if (isColorSimilar(pixels[rowOffset + x], targetRgb, safeTolerance)) {
                    count++
                    sumX += x
                    sumY += y
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
                x += safeStride
            }
            y += safeStride
        }

        if (count < required) return null
        val cx = (sumX / count).toInt()
        val cy = (sumY / count).toInt()
        return MatchHit(
            x = cx,
            y = cy,
            left = minX,
            top = minY,
            right = maxX,
            bottom = maxY,
            matchedText = formatHexColor(targetRgb),
            confidence = (count.toFloat() / required.toFloat()).coerceAtMost(1f)
        )
    }

    fun findColor(
        bitmap: Bitmap,
        colorHex: String,
        tolerance: Int,
        minMatchPixels: Int,
        roi: NormalizedRect?,
        stride: Int = 2
    ): MatchHit? {
        val targetRgb = parseHexColor(colorHex) ?: return null
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return findColorInPixels(pixels, width, height, targetRgb, tolerance, minMatchPixels, roi, stride)
    }
}

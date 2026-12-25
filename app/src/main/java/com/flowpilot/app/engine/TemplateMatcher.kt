package com.flowpilot.app.engine

import android.graphics.Bitmap
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.NormalizedRect
import kotlin.math.abs

object TemplateMatcher {

    private data class Candidate(val x: Int, val y: Int, val score: Float)

    fun findTemplateInPixels(
        screenPixels: IntArray,
        screenWidth: Int,
        screenHeight: Int,
        templatePixels: IntArray,
        templateWidth: Int,
        templateHeight: Int,
        threshold: Float,
        roi: NormalizedRect?
    ): MatchHit? {
        if (screenWidth <= 0 || screenHeight <= 0 || templateWidth <= 0 || templateHeight <= 0) {
            return null
        }
        if (templateWidth > screenWidth || templateHeight > screenHeight) {
            return null
        }
        if (screenPixels.size < screenWidth * screenHeight || templatePixels.size < templateWidth * templateHeight) {
            return null
        }

        val roiLeft = ((roi?.left ?: 0f).coerceIn(0f, 1f) * screenWidth).toInt()
        val roiTop = ((roi?.top ?: 0f).coerceIn(0f, 1f) * screenHeight).toInt()
        val roiRight = ((roi?.right ?: 1f).coerceIn(0f, 1f) * screenWidth).toInt().coerceAtMost(screenWidth)
        val roiBottom = ((roi?.bottom ?: 1f).coerceIn(0f, 1f) * screenHeight).toInt().coerceAtMost(screenHeight)

        val maxStartX = roiRight - templateWidth
        val maxStartY = roiBottom - templateHeight
        if (maxStartX < roiLeft || maxStartY < roiTop) return null

        val safeThreshold = threshold.coerceIn(0.1f, 1f)
        val coarseStride = if (screenWidth >= 400 && screenHeight >= 400) 4 else 1
        val tplSampleStep = if (templateWidth >= 24 && templateHeight >= 24) 3 else 1

        // Stage 1: coarse search keeping top 5 candidates
        val topCandidates = mutableListOf<Candidate>()
        var y = roiTop
        while (y <= maxStartY) {
            var x = roiLeft
            while (x <= maxStartX) {
                val score = computeSadScore(
                    screenPixels,
                    screenWidth,
                    templatePixels,
                    templateWidth,
                    templateHeight,
                    x,
                    y,
                    tplSampleStep,
                    minAcceptableScore = (safeThreshold - 0.12f).coerceAtLeast(0.1f)
                )
                if (score >= (safeThreshold - 0.12f).coerceAtLeast(0.1f)) {
                    topCandidates.add(Candidate(x, y, score))
                    topCandidates.sortByDescending { it.score }
                    if (topCandidates.size > 5) {
                        topCandidates.removeAt(topCandidates.lastIndex)
                    }
                }
                x += coarseStride
            }
            y += coarseStride
        }

        if (topCandidates.isEmpty()) return null

        // Stage 2: refine around each coarse candidate at full resolution
        val refineRadius = if (coarseStride > 1) 4 else 0
        val refineStep = if (templateWidth >= 64 && templateHeight >= 64) 2 else 1
        var bestX = topCandidates.first().x
        var bestY = topCandidates.first().y
        var bestScore = -1f

        for (candidate in topCandidates) {
            val minX = (candidate.x - refineRadius).coerceAtLeast(roiLeft)
            val maxX = (candidate.x + refineRadius).coerceAtMost(maxStartX)
            val minY = (candidate.y - refineRadius).coerceAtLeast(roiTop)
            val maxY = (candidate.y + refineRadius).coerceAtMost(maxStartY)
            for (ry in minY..maxY) {
                for (rx in minX..maxX) {
                    val score = computeSadScore(
                        screenPixels,
                        screenWidth,
                        templatePixels,
                        templateWidth,
                        templateHeight,
                        rx,
                        ry,
                        refineStep,
                        minAcceptableScore = maxOf(bestScore, safeThreshold)
                    )
                    if (score > bestScore) {
                        bestScore = score
                        bestX = rx
                        bestY = ry
                    }
                }
            }
        }

        if (bestScore < safeThreshold) return null
        return MatchHit(
            x = bestX + templateWidth / 2,
            y = bestY + templateHeight / 2,
            left = bestX,
            top = bestY,
            right = bestX + templateWidth,
            bottom = bestY + templateHeight,
            matchedText = "template",
            confidence = bestScore
        )
    }

    private fun computeSadScore(
        screenPixels: IntArray,
        screenWidth: Int,
        templatePixels: IntArray,
        templateWidth: Int,
        templateHeight: Int,
        offsetX: Int,
        offsetY: Int,
        step: Int,
        minAcceptableScore: Float
    ): Float {
        var totalDiff = 0L
        var samples = 0L
        val maxSamplesEstimate = ((templateHeight + step - 1) / step).toLong() * ((templateWidth + step - 1) / step).toLong()
        val maxAllowedDiff = ((1f - minAcceptableScore) * maxSamplesEstimate * 765f).toLong()

        var ty = 0
        while (ty < templateHeight) {
            val screenRow = (offsetY + ty) * screenWidth + offsetX
            val tplRow = ty * templateWidth
            var tx = 0
            while (tx < templateWidth) {
                val sc = screenPixels[screenRow + tx]
                val tc = templatePixels[tplRow + tx]
                totalDiff += abs(((sc shr 16) and 0xFF) - ((tc shr 16) and 0xFF))
                totalDiff += abs(((sc shr 8) and 0xFF) - ((tc shr 8) and 0xFF))
                totalDiff += abs((sc and 0xFF) - (tc and 0xFF))
                samples++
                tx += step
            }
            if (totalDiff > maxAllowedDiff) {
                return 0f
            }
            ty += step
        }

        if (samples == 0L) return 0f
        val avgNormalizedDiff = totalDiff.toFloat() / (samples.toFloat() * 765f)
        return (1f - avgNormalizedDiff).coerceIn(0f, 1f)
    }

    fun findTemplate(
        screen: Bitmap,
        template: Bitmap,
        threshold: Float,
        roi: NormalizedRect?
    ): MatchHit? {
        val sw = screen.width
        val sh = screen.height
        val tw = template.width
        val th = template.height
        val screenPixels = IntArray(sw * sh)
        val templatePixels = IntArray(tw * th)
        screen.getPixels(screenPixels, 0, sw, 0, 0, sw, sh)
        template.getPixels(templatePixels, 0, tw, 0, 0, tw, th)
        return findTemplateInPixels(
            screenPixels = screenPixels,
            screenWidth = sw,
            screenHeight = sh,
            templatePixels = templatePixels,
            templateWidth = tw,
            templateHeight = th,
            threshold = threshold,
            roi = roi
        )
    }
}

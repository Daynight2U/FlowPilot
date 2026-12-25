package com.flowpilot.app.engine

import android.graphics.Bitmap
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.TargetSpec
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

object OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun findText(bitmap: Bitmap, target: TargetSpec): MatchHit? {
        if (target.text.isBlank()) return null

        val roi = target.roi
        val cropLeft = if (roi != null) (roi.left.coerceIn(0f, 1f) * bitmap.width).toInt() else 0
        val cropTop = if (roi != null) (roi.top.coerceIn(0f, 1f) * bitmap.height).toInt() else 0
        val cropRight = if (roi != null) (roi.right.coerceIn(0f, 1f) * bitmap.width).toInt().coerceAtMost(bitmap.width) else bitmap.width
        val cropBottom = if (roi != null) (roi.bottom.coerceIn(0f, 1f) * bitmap.height).toInt().coerceAtMost(bitmap.height) else bitmap.height

        val cropWidth = cropRight - cropLeft
        val cropHeight = cropBottom - cropTop
        if (cropWidth <= 8 || cropHeight <= 8) return null

        val needsCrop = roi != null && (cropLeft > 0 || cropTop > 0 || cropWidth < bitmap.width || cropHeight < bitmap.height)
        val inputBitmap = if (needsCrop) {
            Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropWidth, cropHeight)
        } else {
            bitmap
        }

        return try {
            val result = recognize(inputBitmap) ?: return null
            val candidates = mutableListOf<MatchHit>()

            for (block in result.textBlocks) {
                for (line in block.lines) {
                    val lineBox = line.boundingBox
                    if (lineBox != null && NodeMatcher.matchesText(line.text, target.text, target.matchMode)) {
                        candidates.add(
                            MatchHit(
                                x = cropLeft + lineBox.centerX(),
                                y = cropTop + lineBox.centerY(),
                                left = cropLeft + lineBox.left,
                                top = cropTop + lineBox.top,
                                right = cropLeft + lineBox.right,
                                bottom = cropTop + lineBox.bottom,
                                matchedText = line.text,
                                confidence = 0.95f
                            )
                        )
                    } else {
                        for (element in line.elements) {
                            val elemBox = element.boundingBox ?: continue
                            if (NodeMatcher.matchesText(element.text, target.text, target.matchMode)) {
                                candidates.add(
                                    MatchHit(
                                        x = cropLeft + elemBox.centerX(),
                                        y = cropTop + elemBox.centerY(),
                                        left = cropLeft + elemBox.left,
                                        top = cropTop + elemBox.top,
                                        right = cropLeft + elemBox.right,
                                        bottom = cropTop + elemBox.bottom,
                                        matchedText = element.text,
                                        confidence = 0.9f
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (candidates.isEmpty()) null else candidates[target.index.coerceIn(0, candidates.lastIndex)]
        } finally {
            if (needsCrop && !inputBitmap.isRecycled) {
                inputBitmap.recycle()
            }
        }
    }

    private suspend fun recognize(bitmap: Bitmap): Text? = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
            .addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
    }
}

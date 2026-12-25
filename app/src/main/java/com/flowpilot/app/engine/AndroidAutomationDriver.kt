package com.flowpilot.app.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.flowpilot.app.data.TemplateStorage
import com.flowpilot.app.model.ClickStrategy
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.SystemKeyAction
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TargetType
import com.flowpilot.app.service.FlowAccessibilityService
import com.flowpilot.app.service.ScreenCaptureService
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class AndroidAutomationDriver(
    private val context: Context,
    private val templateStorage: TemplateStorage
) : AutomationDriver {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun getScreenSize(): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
    }

    override fun getCurrentPackage(): String =
        FlowAccessibilityService.currentPackageName.value

    private suspend fun grabScreenBitmap(): Bitmap? {
        val viaProjection = ScreenCaptureService.captureBitmap()
        if (viaProjection != null) return viaProjection
        val service = FlowAccessibilityService.instance ?: return null
        val first = service.captureScreenBitmap()
        if (first != null) return first
        // Android 11+ takeScreenshot() can be rate-limited; retry once after a short delay
        delay(350L)
        return service.captureScreenBitmap()
    }

    override suspend fun findTarget(target: TargetSpec): MatchHit? {
        return when (target.type) {
            TargetType.AUTO_TEXT -> {
                val service = FlowAccessibilityService.instance
                val nodeHit = if (service != null) {
                    NodeMatcher.findNode(service, target, context.packageName)
                } else {
                    null
                }
                if (nodeHit != null) return nodeHit
                val bitmap = grabScreenBitmap() ?: return null
                try {
                    OcrEngine.findText(bitmap, target)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            TargetType.UI_NODE -> {
                val service = FlowAccessibilityService.instance ?: return null
                NodeMatcher.findNode(service, target, context.packageName)
            }
            TargetType.OCR_TEXT -> {
                val bitmap = grabScreenBitmap() ?: return null
                try {
                    OcrEngine.findText(bitmap, target)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            TargetType.COLOR -> {
                val bitmap = grabScreenBitmap() ?: return null
                try {
                    withContext(Dispatchers.Default) {
                        ColorMatcher.findColor(
                            bitmap = bitmap,
                            colorHex = target.colorHex,
                            tolerance = target.colorTolerance,
                            minMatchPixels = target.minMatchPixels,
                            roi = target.roi
                        )
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            TargetType.IMAGE_TEMPLATE -> {
                val template = templateStorage.loadTemplate(target.templateName) ?: return null
                val screen = grabScreenBitmap()
                if (screen == null) {
                    if (!template.isRecycled) template.recycle()
                    return null
                }
                try {
                    withContext(Dispatchers.Default) {
                        TemplateMatcher.findTemplate(
                            screen = screen,
                            template = template,
                            threshold = target.imageThreshold,
                            roi = target.roi
                        )
                    }
                } finally {
                    if (!screen.isRecycled) screen.recycle()
                    if (!template.isRecycled) template.recycle()
                }
            }
        }
    }

    override suspend fun clickTarget(
        target: TargetSpec,
        strategy: ClickStrategy,
        offsetX: Int,
        offsetY: Int,
        jitterPx: Int
    ): MatchHit? {
        val service = FlowAccessibilityService.instance ?: return null
        if (target.type == TargetType.AUTO_TEXT && strategy == ClickStrategy.AUTO) {
            val nodeHit = NodeMatcher.clickNodeOrCenter(
                service = service,
                target = target,
                selfPackageName = context.packageName,
                strategy = strategy,
                offsetX = offsetX,
                offsetY = offsetY,
                jitterPx = jitterPx
            )
            if (nodeHit != null) return nodeHit
        }

        if (target.type == TargetType.UI_NODE) {
            return NodeMatcher.clickNodeOrCenter(
                service = service,
                target = target,
                selfPackageName = context.packageName,
                strategy = strategy,
                offsetX = offsetX,
                offsetY = offsetY,
                jitterPx = jitterPx
            )
        }

        val hit = findTarget(target) ?: return null
        val jx = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val jy = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val tapX = (hit.x + offsetX + jx).coerceAtLeast(1).toFloat()
        val tapY = (hit.y + offsetY + jy).coerceAtLeast(1).toFloat()
        val ok = service.dispatchTap(tapX, tapY, 80L)
        return if (ok) hit.copy(x = tapX.toInt(), y = tapY.toInt()) else null
    }

    override suspend fun tapCoord(
        xRatio: Float,
        yRatio: Float,
        durationMs: Long,
        jitterPx: Int
    ): Boolean {
        val service = FlowAccessibilityService.instance ?: return false
        val (w, h) = getScreenSize()
        val jx = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val jy = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val x = (xRatio.coerceIn(0f, 1f) * w + jx).coerceIn(1f, w.toFloat())
        val y = (yRatio.coerceIn(0f, 1f) * h + jy).coerceIn(1f, h.toFloat())
        return service.dispatchTap(x, y, durationMs.coerceAtLeast(20L))
    }

    override suspend fun swipe(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long
    ): Boolean {
        val service = FlowAccessibilityService.instance ?: return false
        val (w, h) = getScreenSize()
        val sx = (startXRatio.coerceIn(0f, 1f) * w).coerceIn(1f, w.toFloat())
        val sy = (startYRatio.coerceIn(0f, 1f) * h).coerceIn(1f, h.toFloat())
        val ex = (endXRatio.coerceIn(0f, 1f) * w).coerceIn(1f, w.toFloat())
        val ey = (endYRatio.coerceIn(0f, 1f) * h).coerceIn(1f, h.toFloat())
        return service.dispatchSwipe(sx, sy, ex, ey, durationMs.coerceAtLeast(80L))
    }

    override suspend fun inputText(target: TargetSpec, text: String, clearBefore: Boolean): Boolean {
        val service = FlowAccessibilityService.instance ?: return false
        return NodeMatcher.inputTextToNode(service, target, text, clearBefore, context.packageName)
    }

    override suspend fun performGlobalAction(action: SystemKeyAction): Boolean {
        val service = FlowAccessibilityService.instance ?: return false
        return service.performSystemAction(action)
    }

    override suspend fun launchApp(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName.trim()) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun showToast(message: String) {
        if (message.isBlank()) return
        mainHandler.post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

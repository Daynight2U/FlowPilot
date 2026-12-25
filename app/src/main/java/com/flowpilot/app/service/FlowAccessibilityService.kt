package com.flowpilot.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.flowpilot.app.model.SystemKeyAction
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class FlowAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            _currentPackageName.value = pkg
        }
        val cls = event.className?.toString().orEmpty()
        if (cls.isNotBlank() && pkg != packageName) {
            _currentClassName.value = cls
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    suspend fun dispatchTap(x: Float, y: Float, durationMs: Long = 80L): Boolean {
        val safeDuration = durationMs.coerceIn(20L, 1000L)
        val path = Path().apply {
            moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f))
            lineTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        return dispatchGestureAsync(
            GestureDescription.Builder().addStroke(stroke).build(),
            timeoutMs = safeDuration + 1500L
        )
    }

    suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 400L
    ): Boolean {
        val safeDuration = durationMs.coerceIn(50L, 5000L)
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        return dispatchGestureAsync(
            GestureDescription.Builder().addStroke(stroke).build(),
            timeoutMs = safeDuration + 1500L
        )
    }

    private suspend fun dispatchGestureAsync(gesture: GestureDescription, timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val dispatched = runCatching {
                    dispatchGesture(
                        gesture,
                        object : GestureResultCallback() {
                            override fun onCompleted(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onCancelled(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(false)
                            }
                        },
                        null
                    )
                }.getOrDefault(false)
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false

    fun performSystemAction(action: SystemKeyAction): Boolean {
        val code = when (action) {
            SystemKeyAction.BACK -> GLOBAL_ACTION_BACK
            SystemKeyAction.HOME -> GLOBAL_ACTION_HOME
            SystemKeyAction.RECENTS -> GLOBAL_ACTION_RECENTS
            SystemKeyAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
        }
        return performGlobalAction(code)
    }

    suspend fun captureScreenBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    takeScreenshot(
                        Display.DEFAULT_DISPLAY,
                        mainExecutor,
                        object : TakeScreenshotCallback {
                            override fun onSuccess(screenshot: ScreenshotResult) {
                                val buffer = screenshot.hardwareBuffer
                                val bitmap = try {
                                    val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                    wrapped?.copy(Bitmap.Config.ARGB_8888, false).also {
                                        wrapped?.recycle()
                                    }
                                } catch (_: Throwable) {
                                    null
                                } finally {
                                    buffer.close()
                                }
                                if (cont.isActive) cont.resume(bitmap)
                            }

                            override fun onFailure(errorCode: Int) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    companion object {
        @Volatile
        var instance: FlowAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _currentPackageName = MutableStateFlow("")
        val currentPackageName: StateFlow<String> = _currentPackageName.asStateFlow()

        private val _currentClassName = MutableStateFlow("")
        val currentClassName: StateFlow<String> = _currentClassName.asStateFlow()
    }
}

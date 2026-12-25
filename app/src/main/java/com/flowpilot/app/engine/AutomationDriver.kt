package com.flowpilot.app.engine

import com.flowpilot.app.model.ClickStrategy
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.SystemKeyAction
import com.flowpilot.app.model.TargetSpec

interface AutomationDriver {
    fun getScreenSize(): Pair<Int, Int>
    fun getCurrentPackage(): String
    suspend fun findTarget(target: TargetSpec): MatchHit?
    suspend fun clickTarget(
        target: TargetSpec,
        strategy: ClickStrategy,
        offsetX: Int,
        offsetY: Int,
        jitterPx: Int
    ): MatchHit?
    suspend fun tapCoord(xRatio: Float, yRatio: Float, durationMs: Long, jitterPx: Int): Boolean
    suspend fun swipe(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long
    ): Boolean
    suspend fun inputText(target: TargetSpec, text: String, clearBefore: Boolean): Boolean
    suspend fun performGlobalAction(action: SystemKeyAction): Boolean
    suspend fun launchApp(packageName: String): Boolean
    fun showToast(message: String)
}

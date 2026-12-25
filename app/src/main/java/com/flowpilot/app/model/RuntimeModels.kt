package com.flowpilot.app.model

enum class RunnerStatus(val label: String) {
    IDLE("空闲"),
    RUNNING("运行中"),
    PAUSED("已暂停"),
    STOPPING("停止中")
}

enum class LogLevel(val label: String) {
    INFO("信息"),
    MATCH("匹配"),
    WARN("警告"),
    ERROR("错误")
}

data class ExecutionLogEntry(
    val id: String = newId(),
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel,
    val stepName: String,
    val message: String
)

data class MatchHit(
    val x: Int,
    val y: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val matchedText: String = "",
    val confidence: Float = 1f
)

data class UiNodeSnapshot(
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val className: String,
    val packageName: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val isClickable: Boolean,
    val isEditable: Boolean
) {
    fun displayLabel(): String {
        val labelText = text.ifBlank { contentDescription }
        val idShort = viewId.substringAfterLast('/').ifBlank { viewId }
        return buildString {
            if (labelText.isNotBlank()) append("「${labelText.take(24)}」")
            if (idShort.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append("#$idShort")
            }
            if (isEmpty()) append(className.substringAfterLast('.'))
        }
    }
}

data class RunnerSnapshot(
    val status: RunnerStatus = RunnerStatus.IDLE,
    val flowId: String? = null,
    val flowName: String = "",
    val currentStepId: String? = null,
    val currentStepName: String = "",
    val stepCountExecuted: Int = 0
)

data class PickedSample(
    val target: TargetSpec,
    val xRatio: Float? = null,
    val yRatio: Float? = null,
    val colorHex: String? = null,
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
)

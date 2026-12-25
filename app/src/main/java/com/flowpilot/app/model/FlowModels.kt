package com.flowpilot.app.model

import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

fun newId(): String = UUID.randomUUID().toString()

val FlowJson: Json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "kind"
}

@Serializable
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

@Serializable
enum class TextMatchMode(val label: String) {
    CONTAINS("包含"),
    EXACT("完全一致"),
    REGEX("正则匹配")
}

@Serializable
enum class TargetType(val label: String) {
    AUTO_TEXT("智能文字(控件+OCR)"),
    UI_NODE("无障碍控件"),
    OCR_TEXT("屏幕OCR"),
    COLOR("找色"),
    IMAGE_TEMPLATE("找图模板")
}

@Serializable
enum class ClickStrategy(val label: String) {
    AUTO("优先控件点击/回退手势"),
    GESTURE_ONLY("仅坐标手势点击")
}

@Serializable
enum class SystemKeyAction(val label: String) {
    BACK("返回"),
    HOME("桌面"),
    RECENTS("多任务"),
    NOTIFICATIONS("通知栏")
}

@Serializable
enum class LoopMode(val label: String) {
    FIXED_COUNT("固定次数"),
    INFINITE("无限循环"),
    WHILE_CONDITION("满足条件时循环"),
    UNTIL_CONDITION("直到满足条件停止")
}

@Serializable
enum class CompareOp(val label: String) {
    EQUALS("等于"),
    NOT_EQUALS("不等于"),
    CONTAINS("包含"),
    GT("大于"),
    GTE("大于等于"),
    LT("小于"),
    LTE("小于等于")
}

@Serializable
enum class VariableOp(val label: String) {
    SET("设为"),
    INCREMENT("增加"),
    DECREMENT("减少")
}

@Serializable
data class TargetSpec(
    val type: TargetType = TargetType.UI_NODE,
    val text: String = "",
    val matchMode: TextMatchMode = TextMatchMode.CONTAINS,
    val viewId: String = "",
    val className: String = "",
    val packageName: String = "",
    val clickableOnly: Boolean = false,
    val index: Int = 0,
    val colorHex: String = "#FF4081",
    val colorTolerance: Int = 18,
    val minMatchPixels: Int = 6,
    val templateName: String = "",
    val imageThreshold: Float = 0.85f,
    val roi: NormalizedRect? = null
)

@Serializable
sealed class FlowCondition {

    @Serializable
    @SerialName("cond_target_exists")
    data class TargetExists(
        val target: TargetSpec = TargetSpec()
    ) : FlowCondition()

    @Serializable
    @SerialName("cond_target_not_exists")
    data class TargetNotExists(
        val target: TargetSpec = TargetSpec()
    ) : FlowCondition()

    @Serializable
    @SerialName("cond_in_app")
    data class InApp(
        val packageName: String = ""
    ) : FlowCondition()

    @Serializable
    @SerialName("cond_variable_compare")
    data class VariableCompare(
        val varName: String = "count",
        val op: CompareOp = CompareOp.GTE,
        val expected: String = "1"
    ) : FlowCondition()

    @Serializable
    @SerialName("cond_all_of")
    data class AllOf(
        val conditions: List<FlowCondition> = emptyList()
    ) : FlowCondition()

    @Serializable
    @SerialName("cond_any_of")
    data class AnyOf(
        val conditions: List<FlowCondition> = emptyList()
    ) : FlowCondition()
}

@Serializable
sealed class FlowStep {
    abstract val id: String
    abstract val name: String
    abstract val enabled: Boolean

    @Serializable
    @SerialName("step_pull_to_refresh")
    data class PullToRefreshStep(
        override val id: String = newId(),
        override val name: String = "下拉刷新",
        override val enabled: Boolean = true,
        val startYRatio: Float = 0.25f,
        val endYRatio: Float = 0.72f,
        val xRatio: Float = 0.50f,
        val durationMs: Long = 450L,
        val waitAfterMs: Long = 1500L
    ) : FlowStep()

    @Serializable
    @SerialName("step_click_target")
    data class ClickTargetStep(
        override val id: String = newId(),
        override val name: String = "查找并点击",
        override val enabled: Boolean = true,
        val target: TargetSpec = TargetSpec(),
        val timeoutMs: Long = 3000L,
        val clickStrategy: ClickStrategy = ClickStrategy.AUTO,
        val offsetX: Int = 0,
        val offsetY: Int = 0,
        val jitterPx: Int = 4,
        val continueOnFail: Boolean = false
    ) : FlowStep()

    @Serializable
    @SerialName("step_tap_coord")
    data class TapCoordStep(
        override val id: String = newId(),
        override val name: String = "点击坐标",
        override val enabled: Boolean = true,
        val xRatio: Float = 0.5f,
        val yRatio: Float = 0.5f,
        val durationMs: Long = 80L,
        val jitterPx: Int = 4
    ) : FlowStep()

    @Serializable
    @SerialName("step_swipe")
    data class SwipeStep(
        override val id: String = newId(),
        override val name: String = "滑动屏幕",
        override val enabled: Boolean = true,
        val startXRatio: Float = 0.5f,
        val startYRatio: Float = 0.75f,
        val endXRatio: Float = 0.5f,
        val endYRatio: Float = 0.25f,
        val durationMs: Long = 400L
    ) : FlowStep()

    @Serializable
    @SerialName("step_input_text")
    data class InputTextStep(
        override val id: String = newId(),
        override val name: String = "输入文本",
        override val enabled: Boolean = true,
        val target: TargetSpec = TargetSpec(type = TargetType.UI_NODE),
        val text: String = "",
        val clearBefore: Boolean = true
    ) : FlowStep()

    @Serializable
    @SerialName("step_global_action")
    data class GlobalActionStep(
        override val id: String = newId(),
        override val name: String = "系统按键",
        override val enabled: Boolean = true,
        val action: SystemKeyAction = SystemKeyAction.BACK
    ) : FlowStep()

    @Serializable
    @SerialName("step_delay")
    data class DelayStep(
        override val id: String = newId(),
        override val name: String = "等待延时",
        override val enabled: Boolean = true,
        val minMs: Long = 800L,
        val maxMs: Long = 1200L
    ) : FlowStep()

    @Serializable
    @SerialName("step_wait_condition")
    data class WaitForConditionStep(
        override val id: String = newId(),
        override val name: String = "等待条件出现",
        override val enabled: Boolean = true,
        val condition: FlowCondition = FlowCondition.TargetExists(),
        val timeoutMs: Long = 5000L,
        val pollIntervalMs: Long = 400L,
        val failOnTimeout: Boolean = false
    ) : FlowStep()

    @Serializable
    @SerialName("step_if_branch")
    data class IfBranchStep(
        override val id: String = newId(),
        override val name: String = "条件判断 (如果…否则…)",
        override val enabled: Boolean = true,
        val condition: FlowCondition = FlowCondition.TargetExists(),
        val thenSteps: List<FlowStep> = emptyList(),
        val elseSteps: List<FlowStep> = emptyList()
    ) : FlowStep()

    @Serializable
    @SerialName("step_loop")
    data class LoopStep(
        override val id: String = newId(),
        override val name: String = "循环执行",
        override val enabled: Boolean = true,
        val mode: LoopMode = LoopMode.FIXED_COUNT,
        val maxIterations: Int = 10,
        val condition: FlowCondition = FlowCondition.TargetExists(),
        val bodySteps: List<FlowStep> = emptyList()
    ) : FlowStep()

    @Serializable
    @SerialName("step_break_loop")
    data class BreakLoopStep(
        override val id: String = newId(),
        override val name: String = "跳出当前循环",
        override val enabled: Boolean = true
    ) : FlowStep()

    @Serializable
    @SerialName("step_stop_flow")
    data class StopFlowStep(
        override val id: String = newId(),
        override val name: String = "结束整个流程",
        override val enabled: Boolean = true
    ) : FlowStep()

    @Serializable
    @SerialName("step_set_variable")
    data class SetVariableStep(
        override val id: String = newId(),
        override val name: String = "设置/计数变量",
        override val enabled: Boolean = true,
        val varName: String = "count",
        val op: VariableOp = VariableOp.INCREMENT,
        val value: String = "1"
    ) : FlowStep()

    @Serializable
    @SerialName("step_launch_app")
    data class LaunchAppStep(
        override val id: String = newId(),
        override val name: String = "打开指定应用",
        override val enabled: Boolean = true,
        val packageName: String = ""
    ) : FlowStep()

    @Serializable
    @SerialName("step_toast_log")
    data class ToastLogStep(
        override val id: String = newId(),
        override val name: String = "提示与日志",
        override val enabled: Boolean = true,
        val message: String = "",
        val showToast: Boolean = true
    ) : FlowStep()
}

@Serializable
data class AutomationFlow(
    val id: String = newId(),
    val name: String = "未命名流程",
    val description: String = "",
    val enabled: Boolean = true,
    val targetPackage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val steps: List<FlowStep> = emptyList()
)

fun FlowStep.typeLabel(): String = when (this) {
    is FlowStep.PullToRefreshStep -> "下拉刷新"
    is FlowStep.ClickTargetStep -> "查找并点击"
    is FlowStep.TapCoordStep -> "点击坐标"
    is FlowStep.SwipeStep -> "滑动屏幕"
    is FlowStep.InputTextStep -> "输入文本"
    is FlowStep.GlobalActionStep -> "系统按键"
    is FlowStep.DelayStep -> "等待延时"
    is FlowStep.WaitForConditionStep -> "等待条件"
    is FlowStep.IfBranchStep -> "条件分支"
    is FlowStep.LoopStep -> "循环"
    is FlowStep.BreakLoopStep -> "跳出循环"
    is FlowStep.StopFlowStep -> "结束流程"
    is FlowStep.SetVariableStep -> "变量操作"
    is FlowStep.LaunchAppStep -> "打开应用"
    is FlowStep.ToastLogStep -> "提示/日志"
}

fun TargetSpec.summary(): String {
    val roiHint = if (roi != null) " [限定区域]" else ""
    return when (type) {
        TargetType.AUTO_TEXT -> "智能文字:「${text.ifBlank { "未填写" }}」(${matchMode.label})$roiHint"
        TargetType.UI_NODE -> {
            val parts = buildList {
                if (text.isNotBlank()) add("文字「$text」")
                if (viewId.isNotBlank()) add("ID:$viewId")
                if (className.isNotBlank()) add(className.substringAfterLast('.'))
            }
            "控件:${parts.ifEmpty { listOf("未配置") }.joinToString("+")}$roiHint"
        }
        TargetType.OCR_TEXT -> "OCR:「${text.ifBlank { "未填写" }}」(${matchMode.label})$roiHint"
        TargetType.COLOR -> "找色:$colorHex(容差$colorTolerance)$roiHint"
        TargetType.IMAGE_TEMPLATE -> "找图:${templateName.ifBlank { "未选模板" }}(${(imageThreshold * 100).toInt()}%)$roiHint"
    }
}

fun FlowCondition.summary(): String = when (this) {
    is FlowCondition.TargetExists -> "出现 ${target.summary()}"
    is FlowCondition.TargetNotExists -> "未出现 ${target.summary()}"
    is FlowCondition.InApp -> "处于应用 ${packageName.ifBlank { "未填写" }}"
    is FlowCondition.VariableCompare -> "变量 $varName ${op.label} $expected"
    is FlowCondition.AllOf -> if (conditions.isEmpty()) "全部满足(空)" else conditions.joinToString(" 且 ") { "(${it.summary()})" }
    is FlowCondition.AnyOf -> if (conditions.isEmpty()) "任一满足(空)" else conditions.joinToString(" 或 ") { "(${it.summary()})" }
}

fun FlowStep.withEnabled(enabled: Boolean): FlowStep = when (this) {
    is FlowStep.PullToRefreshStep -> copy(enabled = enabled)
    is FlowStep.ClickTargetStep -> copy(enabled = enabled)
    is FlowStep.TapCoordStep -> copy(enabled = enabled)
    is FlowStep.SwipeStep -> copy(enabled = enabled)
    is FlowStep.InputTextStep -> copy(enabled = enabled)
    is FlowStep.GlobalActionStep -> copy(enabled = enabled)
    is FlowStep.DelayStep -> copy(enabled = enabled)
    is FlowStep.WaitForConditionStep -> copy(enabled = enabled)
    is FlowStep.IfBranchStep -> copy(enabled = enabled)
    is FlowStep.LoopStep -> copy(enabled = enabled)
    is FlowStep.BreakLoopStep -> copy(enabled = enabled)
    is FlowStep.StopFlowStep -> copy(enabled = enabled)
    is FlowStep.SetVariableStep -> copy(enabled = enabled)
    is FlowStep.LaunchAppStep -> copy(enabled = enabled)
    is FlowStep.ToastLogStep -> copy(enabled = enabled)
}

fun FlowStep.cloneWithNewIds(): FlowStep = when (this) {
    is FlowStep.PullToRefreshStep -> copy(id = newId())
    is FlowStep.ClickTargetStep -> copy(id = newId())
    is FlowStep.TapCoordStep -> copy(id = newId())
    is FlowStep.SwipeStep -> copy(id = newId())
    is FlowStep.InputTextStep -> copy(id = newId())
    is FlowStep.GlobalActionStep -> copy(id = newId())
    is FlowStep.DelayStep -> copy(id = newId())
    is FlowStep.WaitForConditionStep -> copy(id = newId())
    is FlowStep.IfBranchStep -> copy(
        id = newId(),
        thenSteps = thenSteps.map { it.cloneWithNewIds() },
        elseSteps = elseSteps.map { it.cloneWithNewIds() }
    )
    is FlowStep.LoopStep -> copy(
        id = newId(),
        bodySteps = bodySteps.map { it.cloneWithNewIds() }
    )
    is FlowStep.BreakLoopStep -> copy(id = newId())
    is FlowStep.StopFlowStep -> copy(id = newId())
    is FlowStep.SetVariableStep -> copy(id = newId())
    is FlowStep.LaunchAppStep -> copy(id = newId())
    is FlowStep.ToastLogStep -> copy(id = newId())
}

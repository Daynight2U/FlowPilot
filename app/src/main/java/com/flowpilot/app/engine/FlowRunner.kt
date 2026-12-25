package com.flowpilot.app.engine

import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.CompareOp
import com.flowpilot.app.model.ExecutionLogEntry
import com.flowpilot.app.model.FlowCondition
import com.flowpilot.app.model.FlowStep
import com.flowpilot.app.model.LogLevel
import com.flowpilot.app.model.LoopMode
import com.flowpilot.app.model.RunnerSnapshot
import com.flowpilot.app.model.RunnerStatus
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.VariableOp
import com.flowpilot.app.model.summary
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FlowRunner(
    private val driver: AutomationDriver,
    private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private class BreakLoopSignal : Exception()
    private class StopFlowSignal(val reason: String) : Exception(reason)

    private val _snapshot = MutableStateFlow(RunnerSnapshot())
    val snapshot: StateFlow<RunnerSnapshot> = _snapshot.asStateFlow()

    private val _logs = MutableStateFlow<List<ExecutionLogEntry>>(emptyList())
    val logs: StateFlow<List<ExecutionLogEntry>> = _logs.asStateFlow()

    private val variables = mutableMapOf<String, String>()
    private val maxLogs = 300

    @Volatile
    private var paused = false

    private var runJob: Job? = null

    fun start(flow: AutomationFlow) {
        if (runJob?.isActive == true) {
            log(LogLevel.WARN, "调度器", "已有流程正在运行，先停止旧任务")
            runJob?.cancel()
        }
        paused = false
        variables.clear()
        _snapshot.value = RunnerSnapshot(
            status = RunnerStatus.RUNNING,
            flowId = flow.id,
            flowName = flow.name,
            currentStepName = "准备启动",
            stepCountExecuted = 0
        )
        log(LogLevel.INFO, flow.name, "开始执行流程，共 ${flow.steps.size} 个顶层步骤")

        runJob = externalScope.launch {
            try {
                if (flow.targetPackage.isNotBlank()) {
                    val launched = driver.launchApp(flow.targetPackage)
                    log(
                        if (launched) LogLevel.INFO else LogLevel.WARN,
                        "启动目标应用",
                        if (launched) "已拉起 ${flow.targetPackage}" else "无法拉起 ${flow.targetPackage}，继续执行"
                    )
                    delay(800L)
                }
                executeSteps(flow.steps)
                log(LogLevel.INFO, flow.name, "流程执行完毕")
            } catch (signal: StopFlowSignal) {
                log(LogLevel.INFO, flow.name, "流程主动结束：${signal.reason}")
            } catch (_: BreakLoopSignal) {
                log(LogLevel.WARN, flow.name, "顶层遇到「跳出循环」，已忽略并结束")
            } catch (_: CancellationException) {
                log(LogLevel.WARN, flow.name, "流程已被手动停止")
            } catch (t: Throwable) {
                log(LogLevel.ERROR, flow.name, "执行异常：${t.message ?: t::class.simpleName}")
            } finally {
                paused = false
                _snapshot.value = _snapshot.value.copy(
                    status = RunnerStatus.IDLE,
                    currentStepId = null,
                    currentStepName = ""
                )
            }
        }
    }

    suspend fun runBlockingForTest(flow: AutomationFlow): Map<String, String> {
        paused = false
        variables.clear()
        _snapshot.value = RunnerSnapshot(
            status = RunnerStatus.RUNNING,
            flowId = flow.id,
            flowName = flow.name,
            stepCountExecuted = 0
        )
        try {
            executeSteps(flow.steps)
        } catch (_: StopFlowSignal) {
            // Normal termination
        } finally {
            _snapshot.value = _snapshot.value.copy(status = RunnerStatus.IDLE, currentStepId = null, currentStepName = "")
        }
        return variables.toMap()
    }

    fun pause() {
        if (_snapshot.value.status == RunnerStatus.RUNNING) {
            paused = true
            _snapshot.value = _snapshot.value.copy(status = RunnerStatus.PAUSED)
            log(LogLevel.WARN, "调度器", "流程已暂停")
        }
    }

    fun resume() {
        if (_snapshot.value.status == RunnerStatus.PAUSED) {
            paused = false
            _snapshot.value = _snapshot.value.copy(status = RunnerStatus.RUNNING)
            log(LogLevel.INFO, "调度器", "流程已恢复")
        }
    }

    fun stop() {
        if (runJob?.isActive == true) {
            paused = false
            _snapshot.value = _snapshot.value.copy(status = RunnerStatus.STOPPING)
            runJob?.cancel()
        } else {
            _snapshot.value = _snapshot.value.copy(status = RunnerStatus.IDLE)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun getVariablesSnapshot(): Map<String, String> = variables.toMap()

    private suspend fun checkpoint() {
        while (paused && currentCoroutineContext().isActive) {
            delay(150L)
        }
        if (!currentCoroutineContext().isActive) {
            throw CancellationException("stopped")
        }
    }

    private suspend fun executeSteps(steps: List<FlowStep>) {
        for (step in steps) {
            checkpoint()
            if (!step.enabled) continue

            _snapshot.value = _snapshot.value.copy(
                currentStepId = step.id,
                currentStepName = step.name,
                stepCountExecuted = _snapshot.value.stepCountExecuted + 1
            )
            executeStep(step)
        }
    }

    private suspend fun executeStep(step: FlowStep) {
        when (step) {
            is FlowStep.PullToRefreshStep -> {
                log(LogLevel.INFO, step.name, "执行下拉刷新 (${step.startYRatio} → ${step.endYRatio})")
                val ok = driver.swipe(step.xRatio, step.startYRatio, step.xRatio, step.endYRatio, step.durationMs)
                if (!ok) {
                    log(LogLevel.WARN, step.name, "下拉手势执行失败，请检查无障碍服务")
                }
                if (step.waitAfterMs > 0L) {
                    delay(step.waitAfterMs)
                }
            }

            is FlowStep.ClickTargetStep -> {
                val resolvedTarget = resolveTarget(step.target)
                val deadline = System.currentTimeMillis() + step.timeoutMs.coerceAtLeast(0L)
                var hit = driver.clickTarget(
                    resolvedTarget,
                    step.clickStrategy,
                    step.offsetX,
                    step.offsetY,
                    step.jitterPx
                )
                while (hit == null && System.currentTimeMillis() < deadline) {
                    checkpoint()
                    delay(280L)
                    hit = driver.clickTarget(
                        resolvedTarget,
                        step.clickStrategy,
                        step.offsetX,
                        step.offsetY,
                        step.jitterPx
                    )
                }
                if (hit != null) {
                    variables["_lastMatchSuccess"] = "true"
                    variables["_lastMatchX"] = hit.x.toString()
                    variables["_lastMatchY"] = hit.y.toString()
                    variables["_lastMatchText"] = hit.matchedText
                    log(LogLevel.MATCH, step.name, "已点击 (${hit.x}, ${hit.y}) ${hit.matchedText}")
                } else {
                    variables["_lastMatchSuccess"] = "false"
                    if (step.continueOnFail) {
                        log(LogLevel.WARN, step.name, "未找到目标 ${resolvedTarget.summary()}，已按设置继续执行")
                    } else {
                        log(LogLevel.ERROR, step.name, "超时未找到目标 ${resolvedTarget.summary()}")
                        throw StopFlowSignal("未找到点击目标：${step.name}")
                    }
                }
            }

            is FlowStep.TapCoordStep -> {
                val ok = driver.tapCoord(step.xRatio, step.yRatio, step.durationMs, step.jitterPx)
                log(
                    if (ok) LogLevel.INFO else LogLevel.WARN,
                    step.name,
                    if (ok) "已点击相对坐标 (${formatRatio(step.xRatio)}, ${formatRatio(step.yRatio)})" else "点击坐标失败"
                )
            }

            is FlowStep.SwipeStep -> {
                val ok = driver.swipe(
                    step.startXRatio,
                    step.startYRatio,
                    step.endXRatio,
                    step.endYRatio,
                    step.durationMs
                )
                log(
                    if (ok) LogLevel.INFO else LogLevel.WARN,
                    step.name,
                    if (ok) "滑动完成" else "滑动失败"
                )
            }

            is FlowStep.InputTextStep -> {
                val resolved = interpolateVariables(step.text)
                val ok = driver.inputText(resolveTarget(step.target), resolved, step.clearBefore)
                log(
                    if (ok) LogLevel.MATCH else LogLevel.WARN,
                    step.name,
                    if (ok) "已输入「$resolved」" else "未找到可输入控件"
                )
            }

            is FlowStep.GlobalActionStep -> {
                val ok = driver.performGlobalAction(step.action)
                log(
                    if (ok) LogLevel.INFO else LogLevel.WARN,
                    step.name,
                    "执行系统按键：${step.action.label}" + if (ok) "" else "（失败）"
                )
            }

            is FlowStep.DelayStep -> {
                val low = step.minMs.coerceAtLeast(0L)
                val high = step.maxMs.coerceAtLeast(low)
                val waitMs = if (high > low) Random.nextLong(low, high + 1L) else low
                log(LogLevel.INFO, step.name, "等待 ${waitMs}ms")
                delay(waitMs)
            }

            is FlowStep.WaitForConditionStep -> {
                val deadline = System.currentTimeMillis() + step.timeoutMs.coerceAtLeast(0L)
                val poll = step.pollIntervalMs.coerceAtLeast(100L)
                var met = evaluateCondition(step.condition)
                while (!met && System.currentTimeMillis() < deadline) {
                    checkpoint()
                    delay(poll)
                    met = evaluateCondition(step.condition)
                }
                variables["_lastMatchSuccess"] = met.toString()
                if (met) {
                    log(LogLevel.MATCH, step.name, "条件已出现：${step.condition.summary()}")
                } else if (step.failOnTimeout) {
                    log(LogLevel.ERROR, step.name, "等待超时：${step.condition.summary()}")
                    throw StopFlowSignal("等待条件超时：${step.name}")
                } else {
                    log(LogLevel.WARN, step.name, "等待超时，继续后续步骤：${step.condition.summary()}")
                }
            }

            is FlowStep.IfBranchStep -> {
                val matched = evaluateCondition(step.condition)
                log(
                    if (matched) LogLevel.MATCH else LogLevel.INFO,
                    step.name,
                    if (matched) "条件成立 → 执行满足分支" else "条件未成立 → 执行否则分支"
                )
                if (matched) {
                    executeSteps(step.thenSteps)
                } else {
                    executeSteps(step.elseSteps)
                }
            }

            is FlowStep.LoopStep -> {
                val safetyCap = if (step.maxIterations > 0) step.maxIterations else Int.MAX_VALUE
                var iteration = 0
                try {
                    while (currentCoroutineContext().isActive) {
                        checkpoint()
                        if (step.mode == LoopMode.FIXED_COUNT && iteration >= safetyCap) break
                        if (step.mode == LoopMode.WHILE_CONDITION) {
                            if (iteration >= safetyCap) break
                            if (!evaluateCondition(step.condition)) {
                                log(LogLevel.INFO, step.name, "WHILE 条件不再满足，结束循环")
                                break
                            }
                        }
                        if (step.mode == LoopMode.UNTIL_CONDITION && iteration > 0) {
                            if (evaluateCondition(step.condition)) {
                                log(LogLevel.MATCH, step.name, "UNTIL 条件已达成，结束循环")
                                break
                            }
                            if (iteration >= safetyCap) break
                        }

                        iteration++
                        variables["_loopIndex"] = iteration.toString()
                        log(LogLevel.INFO, step.name, "第 $iteration 轮循环开始")
                        executeSteps(step.bodySteps)
                    }
                } catch (_: BreakLoopSignal) {
                    log(LogLevel.INFO, step.name, "已跳出循环（共执行 $iteration 轮）")
                }
            }

            is FlowStep.BreakLoopStep -> {
                log(LogLevel.INFO, step.name, "触发跳出当前循环")
                throw BreakLoopSignal()
            }

            is FlowStep.StopFlowStep -> {
                throw StopFlowSignal(step.name)
            }

            is FlowStep.SetVariableStep -> {
                val name = step.varName.trim().ifBlank { "var" }
                val currentRaw = variables[name].orEmpty()
                val nextValue = when (step.op) {
                    VariableOp.SET -> interpolateVariables(step.value)
                    VariableOp.INCREMENT -> {
                        val delta = step.value.toDoubleOrNull() ?: 1.0
                        val cur = currentRaw.toDoubleOrNull() ?: 0.0
                        formatNumber(cur + delta)
                    }
                    VariableOp.DECREMENT -> {
                        val delta = step.value.toDoubleOrNull() ?: 1.0
                        val cur = currentRaw.toDoubleOrNull() ?: 0.0
                        formatNumber(cur - delta)
                    }
                }
                variables[name] = nextValue
                log(LogLevel.INFO, step.name, "变量 $name = $nextValue")
            }

            is FlowStep.LaunchAppStep -> {
                val ok = driver.launchApp(step.packageName)
                log(
                    if (ok) LogLevel.INFO else LogLevel.WARN,
                    step.name,
                    if (ok) "打开应用 ${step.packageName}" else "无法打开应用 ${step.packageName}"
                )
            }

            is FlowStep.ToastLogStep -> {
                val text = interpolateVariables(step.message)
                log(LogLevel.INFO, step.name, text)
                if (step.showToast && text.isNotBlank()) {
                    driver.showToast(text)
                }
            }
        }
    }

    suspend fun evaluateCondition(condition: FlowCondition): Boolean = when (condition) {
        is FlowCondition.TargetExists -> {
            val hit = driver.findTarget(resolveTarget(condition.target))
            variables["_lastMatchSuccess"] = (hit != null).toString()
            if (hit != null) {
                variables["_lastMatchX"] = hit.x.toString()
                variables["_lastMatchY"] = hit.y.toString()
                variables["_lastMatchText"] = hit.matchedText
            }
            hit != null
        }

        is FlowCondition.TargetNotExists -> {
            val hit = driver.findTarget(resolveTarget(condition.target))
            hit == null
        }

        is FlowCondition.InApp -> {
            val currentPkg = driver.getCurrentPackage()
            variables["_currentPackage"] = currentPkg
            condition.packageName.isNotBlank() && currentPkg.contains(condition.packageName, ignoreCase = true)
        }

        is FlowCondition.VariableCompare -> {
            val actual = variables[condition.varName.trim()].orEmpty()
            val expected = interpolateVariables(condition.expected)
            val actualNum = actual.toDoubleOrNull()
            val expectedNum = expected.toDoubleOrNull()
            when (condition.op) {
                CompareOp.EQUALS -> actual == expected
                CompareOp.NOT_EQUALS -> actual != expected
                CompareOp.CONTAINS -> actual.contains(expected, ignoreCase = true)
                CompareOp.GT -> actualNum != null && expectedNum != null && actualNum > expectedNum
                CompareOp.GTE -> actualNum != null && expectedNum != null && actualNum >= expectedNum
                CompareOp.LT -> actualNum != null && expectedNum != null && actualNum < expectedNum
                CompareOp.LTE -> actualNum != null && expectedNum != null && actualNum <= expectedNum
            }
        }

        is FlowCondition.AllOf -> condition.conditions.all { evaluateCondition(it) }
        is FlowCondition.AnyOf -> condition.conditions.any { evaluateCondition(it) }
    }

    private fun resolveTarget(target: TargetSpec): TargetSpec =
        if (target.text.contains("{{")) target.copy(text = interpolateVariables(target.text)) else target

    private fun interpolateVariables(template: String): String {
        if (!template.contains("{{")) return template
        return Regex("\\{\\{\\s*([^{}\\s]+)\\s*\\}\\}").replace(template) { match ->
            val key = match.groupValues[1]
            variables[key].orEmpty()
        }
    }

    private fun formatNumber(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private fun formatRatio(value: Float): String =
        String.format("%.2f", value)

    private fun log(level: LogLevel, stepName: String, message: String) {
        val entry = ExecutionLogEntry(
            level = level,
            stepName = stepName,
            message = message
        )
        val current = _logs.value
        val next = if (current.size >= maxLogs) current.drop(current.size - maxLogs + 1) + entry else current + entry
        _logs.value = next
    }
}

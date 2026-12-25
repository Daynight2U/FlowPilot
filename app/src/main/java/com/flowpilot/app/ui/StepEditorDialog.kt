package com.flowpilot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flowpilot.app.model.ClickStrategy
import com.flowpilot.app.model.FlowStep
import com.flowpilot.app.model.LoopMode
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.SystemKeyAction
import com.flowpilot.app.model.VariableOp
import com.flowpilot.app.model.typeLabel

private data class StepChoice(
    val title: String,
    val desc: String,
    val create: () -> FlowStep
)

@Composable
fun AddStepPickerDialog(
    onDismiss: () -> Unit,
    onPick: (FlowStep) -> Unit
) {
    val groups = remember {
        listOf(
            "常用交互" to listOf(
                StepChoice("下拉刷新", "在列表区域执行下拉手势并等待刷新完成") { FlowStep.PullToRefreshStep() },
                StepChoice("查找并点击", "通过控件/OCR/找色/找图查找目标并点击") { FlowStep.ClickTargetStep() },
                StepChoice("点击坐标", "按屏幕相对比例 (0~1) 点击") { FlowStep.TapCoordStep() },
                StepChoice("滑动屏幕", "自定义起点与终点滑动") { FlowStep.SwipeStep() },
                StepChoice("输入文本", "向输入框控件写入文本（支持 {{变量}}）") { FlowStep.InputTextStep() },
                StepChoice("系统按键", "返回 / 桌面 / 多任务 / 通知栏") { FlowStep.GlobalActionStep() }
            ),
            "视觉与等待" to listOf(
                StepChoice("等待条件出现", "轮询等待某个文字/控件/颜色/图片出现") { FlowStep.WaitForConditionStep() },
                StepChoice("等待延时", "随机或固定毫秒等待") { FlowStep.DelayStep() }
            ),
            "逻辑控制" to listOf(
                StepChoice("条件判断 (如果…否则…)", "满足条件执行一套步骤，否则执行另一套") { FlowStep.IfBranchStep() },
                StepChoice("循环执行", "固定次数 / 无限循环 / WHILE / UNTIL") { FlowStep.LoopStep() },
                StepChoice("跳出当前循环", "用于满足条件完成任务后退出循环") { FlowStep.BreakLoopStep() },
                StepChoice("结束整个流程", "立即终止当前自动化流程") { FlowStep.StopFlowStep() }
            ),
            "变量与系统" to listOf(
                StepChoice("设置/计数变量", "设置变量或执行加减计数") { FlowStep.SetVariableStep() },
                StepChoice("打开指定应用", "按包名启动目标 App") { FlowStep.LaunchAppStep() },
                StepChoice("提示与日志", "弹出 Toast 并在日志页记录信息") { FlowStep.ToastLogStep() }
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加步骤") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                groups.forEach { (groupTitle, items) ->
                    Text(
                        text = groupTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    items.forEach { choice ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(choice.create()) },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(choice.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    choice.desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepEditorDialog(
    initialStep: FlowStep,
    lastPickedSample: PickedSample?,
    savedTemplates: List<String>,
    onDismiss: () -> Unit,
    onSave: (FlowStep) -> Unit
) {
    var draft by remember(initialStep.id) { mutableStateOf(initialStep) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑：${draft.typeLabel()}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { nextName -> draft = renameStep(draft, nextName) },
                    label = { Text("步骤名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                when (val s = draft) {
                    is FlowStep.PullToRefreshStep -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RatioField("横向X", s.xRatio, Modifier.weight(1f)) { draft = s.copy(xRatio = it) }
                            RatioField("起点Y", s.startYRatio, Modifier.weight(1f)) { draft = s.copy(startYRatio = it) }
                            RatioField("终点Y", s.endYRatio, Modifier.weight(1f)) { draft = s.copy(endYRatio = it) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LongField("滑动时长(ms)", s.durationMs, Modifier.weight(1f)) { draft = s.copy(durationMs = it) }
                            LongField("刷后等待(ms)", s.waitAfterMs, Modifier.weight(1f)) { draft = s.copy(waitAfterMs = it) }
                        }
                    }

                    is FlowStep.ClickTargetStep -> {
                        TargetEditorSection(
                            target = s.target,
                            onChange = { draft = s.copy(target = it) },
                            lastPickedSample = lastPickedSample,
                            savedTemplates = savedTemplates
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ClickStrategy.entries.forEach { st ->
                                FilterChip(
                                    selected = s.clickStrategy == st,
                                    onClick = { draft = s.copy(clickStrategy = st) },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LongField("超时(ms)", s.timeoutMs, Modifier.weight(1f)) { draft = s.copy(timeoutMs = it) }
                            IntField("随机抖动px", s.jitterPx, Modifier.weight(1f)) { draft = s.copy(jitterPx = it) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IntField("X偏移(px)", s.offsetX, Modifier.weight(1f)) { draft = s.copy(offsetX = it) }
                            IntField("Y偏移(px)", s.offsetY, Modifier.weight(1f)) { draft = s.copy(offsetY = it) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = s.continueOnFail,
                                onCheckedChange = { draft = s.copy(continueOnFail = it) }
                            )
                            Text("未找到时忽略失败并继续执行", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    is FlowStep.TapCoordStep -> {
                        if (lastPickedSample?.xRatio != null && lastPickedSample.yRatio != null) {
                            TextButton(
                                onClick = {
                                    draft = s.copy(
                                        xRatio = lastPickedSample.xRatio,
                                        yRatio = lastPickedSample.yRatio
                                    )
                                }
                            ) {
                                Text("一键填入悬浮窗刚取的坐标")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RatioField("X 比例", s.xRatio, Modifier.weight(1f)) { draft = s.copy(xRatio = it) }
                            RatioField("Y 比例", s.yRatio, Modifier.weight(1f)) { draft = s.copy(yRatio = it) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LongField("按压(ms)", s.durationMs, Modifier.weight(1f)) { draft = s.copy(durationMs = it) }
                            IntField("抖动(px)", s.jitterPx, Modifier.weight(1f)) { draft = s.copy(jitterPx = it) }
                        }
                    }

                    is FlowStep.SwipeStep -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RatioField("起X", s.startXRatio, Modifier.weight(1f)) { draft = s.copy(startXRatio = it) }
                            RatioField("起Y", s.startYRatio, Modifier.weight(1f)) { draft = s.copy(startYRatio = it) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RatioField("终X", s.endXRatio, Modifier.weight(1f)) { draft = s.copy(endXRatio = it) }
                            RatioField("终Y", s.endYRatio, Modifier.weight(1f)) { draft = s.copy(endYRatio = it) }
                        }
                        LongField("滑动时长(ms)", s.durationMs, Modifier.fillMaxWidth()) { draft = s.copy(durationMs = it) }
                    }

                    is FlowStep.InputTextStep -> {
                        OutlinedTextField(
                            value = s.text,
                            onValueChange = { draft = s.copy(text = it) },
                            label = { Text("输入内容（支持 {{变量}}）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = s.clearBefore,
                                onCheckedChange = { draft = s.copy(clearBefore = it) }
                            )
                            Text("输入前清空原内容", style = MaterialTheme.typography.bodySmall)
                        }
                        TargetEditorSection(
                            target = s.target,
                            onChange = { draft = s.copy(target = it) },
                            lastPickedSample = lastPickedSample,
                            savedTemplates = savedTemplates,
                            title = "目标输入框控件（留空则输入当前焦点框）"
                        )
                    }

                    is FlowStep.GlobalActionStep -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SystemKeyAction.entries.forEach { act ->
                                FilterChip(
                                    selected = s.action == act,
                                    onClick = { draft = s.copy(action = act) },
                                    label = { Text(act.label) }
                                )
                            }
                        }
                    }

                    is FlowStep.DelayStep -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LongField("最短(ms)", s.minMs, Modifier.weight(1f)) { draft = s.copy(minMs = it) }
                            LongField("最长(ms)", s.maxMs, Modifier.weight(1f)) { draft = s.copy(maxMs = it) }
                        }
                    }

                    is FlowStep.WaitForConditionStep -> {
                        ConditionEditorSection(
                            condition = s.condition,
                            onChange = { draft = s.copy(condition = it) },
                            lastPickedSample = lastPickedSample,
                            savedTemplates = savedTemplates
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LongField("最长等待(ms)", s.timeoutMs, Modifier.weight(1f)) { draft = s.copy(timeoutMs = it) }
                            LongField("轮询间隔(ms)", s.pollIntervalMs, Modifier.weight(1f)) { draft = s.copy(pollIntervalMs = it) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = s.failOnTimeout,
                                onCheckedChange = { draft = s.copy(failOnTimeout = it) }
                            )
                            Text("超时后停止整个流程", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    is FlowStep.IfBranchStep -> {
                        ConditionEditorSection(
                            condition = s.condition,
                            onChange = { draft = s.copy(condition = it) },
                            lastPickedSample = lastPickedSample,
                            savedTemplates = savedTemplates,
                            title = "如果满足以下条件，则执行「满足分支」，否则执行「否则分支」"
                        )
                    }

                    is FlowStep.LoopStep -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LoopMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = s.mode == mode,
                                    onClick = { draft = s.copy(mode = mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        if (s.mode != LoopMode.INFINITE) {
                            IntField(
                                label = if (s.mode == LoopMode.FIXED_COUNT) "循环次数" else "安全最大次数 (防死循环)",
                                value = s.maxIterations,
                                modifier = Modifier.fillMaxWidth()
                            ) { draft = s.copy(maxIterations = it.coerceAtLeast(1)) }
                        }
                        if (s.mode == LoopMode.WHILE_CONDITION || s.mode == LoopMode.UNTIL_CONDITION) {
                            ConditionEditorSection(
                                condition = s.condition,
                                onChange = { draft = s.copy(condition = it) },
                                lastPickedSample = lastPickedSample,
                                savedTemplates = savedTemplates,
                                title = if (s.mode == LoopMode.WHILE_CONDITION) "满足时继续循环" else "满足时停止循环"
                            )
                        }
                    }

                    is FlowStep.BreakLoopStep -> {
                        Text("执行到该步骤时立即跳出最内层循环。", style = MaterialTheme.typography.bodySmall)
                    }

                    is FlowStep.StopFlowStep -> {
                        Text("执行到该步骤时立即结束整个流程。", style = MaterialTheme.typography.bodySmall)
                    }

                    is FlowStep.SetVariableStep -> {
                        OutlinedTextField(
                            value = s.varName,
                            onValueChange = { draft = s.copy(varName = it) },
                            label = { Text("变量名") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VariableOp.entries.forEach { op ->
                                FilterChip(
                                    selected = s.op == op,
                                    onClick = { draft = s.copy(op = op) },
                                    label = { Text(op.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = s.value,
                            onValueChange = { draft = s.copy(value = it) },
                            label = { Text("数值 / 文本") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is FlowStep.LaunchAppStep -> {
                        OutlinedTextField(
                            value = s.packageName,
                            onValueChange = { draft = s.copy(packageName = it) },
                            label = { Text("目标应用包名") },
                            placeholder = { Text("例如：com.tencent.mm") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is FlowStep.ToastLogStep -> {
                        OutlinedTextField(
                            value = s.message,
                            onValueChange = { draft = s.copy(message = it) },
                            label = { Text("提示内容（支持 {{变量}}）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = s.showToast,
                                onCheckedChange = { draft = s.copy(showToast = it) }
                            )
                            Text("同时弹出屏幕 Toast 提示", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(onClick = { onSave(draft) }) { Text("保存") }
        }
    )
}

@Composable
private fun LongField(
    label: String,
    value: Long,
    modifier: Modifier = Modifier,
    onChange: (Long) -> Unit
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toLongOrNull()?.let { onChange(it.coerceAtLeast(0L)) }
        },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun IntField(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toIntOrNull()?.let { onChange(it) }
        },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

private fun renameStep(step: FlowStep, newName: String): FlowStep = when (step) {
    is FlowStep.PullToRefreshStep -> step.copy(name = newName)
    is FlowStep.ClickTargetStep -> step.copy(name = newName)
    is FlowStep.TapCoordStep -> step.copy(name = newName)
    is FlowStep.SwipeStep -> step.copy(name = newName)
    is FlowStep.InputTextStep -> step.copy(name = newName)
    is FlowStep.GlobalActionStep -> step.copy(name = newName)
    is FlowStep.DelayStep -> step.copy(name = newName)
    is FlowStep.WaitForConditionStep -> step.copy(name = newName)
    is FlowStep.IfBranchStep -> step.copy(name = newName)
    is FlowStep.LoopStep -> step.copy(name = newName)
    is FlowStep.BreakLoopStep -> step.copy(name = newName)
    is FlowStep.StopFlowStep -> step.copy(name = newName)
    is FlowStep.SetVariableStep -> step.copy(name = newName)
    is FlowStep.LaunchAppStep -> step.copy(name = newName)
    is FlowStep.ToastLogStep -> step.copy(name = newName)
}

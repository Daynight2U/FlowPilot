package com.flowpilot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.BranchSlot
import com.flowpilot.app.model.FlowStep
import com.flowpilot.app.model.LoopMode
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.StepTreeOps
import com.flowpilot.app.model.summary
import com.flowpilot.app.model.typeLabel
import com.flowpilot.app.model.withEnabled

private data class AddTarget(val parentId: String?, val slot: BranchSlot)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowEditorScreen(
    initialFlow: AutomationFlow,
    lastPickedSample: PickedSample?,
    savedTemplates: List<String>,
    onBack: () -> Unit,
    onSave: (AutomationFlow) -> Unit,
    onRunFlow: (AutomationFlow) -> Unit
) {
    var flow by remember(initialFlow.id) { mutableStateOf(initialFlow) }
    var editingStep by remember { mutableStateOf<FlowStep?>(null) }
    var addTarget by remember { mutableStateOf<AddTarget?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编排流程", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onSave(flow)
                            onRunFlow(flow)
                        }
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "运行")
                    }
                    IconButton(
                        onClick = {
                            onSave(flow)
                            onBack()
                        }
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "保存")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = flow.name,
                            onValueChange = { flow = flow.copy(name = it) },
                            label = { Text("流程名称") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = flow.description,
                            onValueChange = { flow = flow.copy(description = it) },
                            label = { Text("说明备注（可选）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = flow.targetPackage,
                            onValueChange = { flow = flow.copy(targetPackage = it) },
                            label = { Text("启动前自动打开的应用包名（可选）") },
                            placeholder = { Text("留空则在当前页面直接开始") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "共 ${StepTreeOps.countSteps(flow.steps)} 个步骤（支持嵌套条件判断与循环）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                StepListSection(
                    steps = flow.steps,
                    depth = 0,
                    onEdit = { editingStep = it },
                    onToggle = { id, enabled ->
                        val found = StepTreeOps.findStep(flow.steps, id) ?: return@StepListSection
                        flow = flow.copy(steps = StepTreeOps.updateStep(flow.steps, found.withEnabled(enabled)))
                    },
                    onMove = { id, delta ->
                        flow = flow.copy(steps = StepTreeOps.moveStep(flow.steps, id, delta))
                    },
                    onDuplicate = { id ->
                        flow = flow.copy(steps = StepTreeOps.duplicateStep(flow.steps, id))
                    },
                    onDelete = { id ->
                        flow = flow.copy(steps = StepTreeOps.deleteStep(flow.steps, id))
                    },
                    onAddChild = { parentId, slot ->
                        addTarget = AddTarget(parentId, slot)
                    }
                )
            }

            item {
                OutlinedButton(
                    onClick = { addTarget = AddTarget(null, BranchSlot.ROOT) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("  添加顶层步骤")
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    addTarget?.let { target ->
        AddStepPickerDialog(
            onDismiss = { addTarget = null },
            onPick = { newStep ->
                flow = flow.copy(steps = StepTreeOps.addStep(flow.steps, target.parentId, target.slot, newStep))
                addTarget = null
                editingStep = newStep
            }
        )
    }

    editingStep?.let { step ->
        StepEditorDialog(
            initialStep = step,
            lastPickedSample = lastPickedSample,
            savedTemplates = savedTemplates,
            onDismiss = { editingStep = null },
            onSave = { updated ->
                flow = flow.copy(steps = StepTreeOps.updateStep(flow.steps, updated))
                editingStep = null
            }
        )
    }
}

@Composable
private fun StepListSection(
    steps: List<FlowStep>,
    depth: Int,
    onEdit: (FlowStep) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddChild: (String?, BranchSlot) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (steps.isEmpty() && depth == 0) {
            Text(
                text = "还没有步骤，点击下方「添加顶层步骤」开始编排。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        steps.forEachIndexed { idx, step ->
            StepTreeCard(
                step = step,
                index = idx,
                total = steps.size,
                depth = depth,
                onEdit = onEdit,
                onToggle = onToggle,
                onMove = onMove,
                onDuplicate = onDuplicate,
                onDelete = onDelete,
                onAddChild = onAddChild
            )
        }
    }
}

@Composable
private fun StepTreeCard(
    step: FlowStep,
    index: Int,
    total: Int,
    depth: Int,
    onEdit: (FlowStep) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddChild: (String?, BranchSlot) -> Unit
) {
    val accent = when (step) {
        is FlowStep.IfBranchStep -> Color(0xFF00897B)
        is FlowStep.LoopStep -> Color(0xFF6A1B9A)
        is FlowStep.PullToRefreshStep -> Color(0xFF0277BD)
        is FlowStep.ClickTargetStep, is FlowStep.TapCoordStep -> Color(0xFF3949AB)
        is FlowStep.WaitForConditionStep -> Color(0xFFEF6C00)
        is FlowStep.BreakLoopStep, is FlowStep.StopFlowStep -> Color(0xFFC62828)
        else -> Color(0xFF546E7A)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit(step) },
        colors = CardDefaults.cardColors(
            containerColor = if (step.enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(38.dp)
                        .background(accent, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${step.typeLabel()} · ${step.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (step.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stepSummaryText(step),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Switch(
                    checked = step.enabled,
                    onCheckedChange = { onToggle(step.id, it) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    enabled = index > 0,
                    onClick = { onMove(step.id, -1) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    enabled = index < total - 1,
                    onClick = { onMove(step.id, 1) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { onDuplicate(step.id) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "复制", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { onDelete(step.id) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                }
            }

            if (step is FlowStep.IfBranchStep) {
                Spacer(modifier = Modifier.height(4.dp))
                NestedBranchBox(
                    label = "满足时执行 (${step.thenSteps.size})",
                    barColor = Color(0xFF00897B),
                    steps = step.thenSteps,
                    depth = depth + 1,
                    onEdit = onEdit,
                    onToggle = onToggle,
                    onMove = onMove,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                    onAddChild = onAddChild,
                    onAddHere = { onAddChild(step.id, BranchSlot.THEN) }
                )
                Spacer(modifier = Modifier.height(6.dp))
                NestedBranchBox(
                    label = "否则执行 (${step.elseSteps.size})",
                    barColor = Color(0xFF78909C),
                    steps = step.elseSteps,
                    depth = depth + 1,
                    onEdit = onEdit,
                    onToggle = onToggle,
                    onMove = onMove,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                    onAddChild = onAddChild,
                    onAddHere = { onAddChild(step.id, BranchSlot.ELSE) }
                )
            } else if (step is FlowStep.LoopStep) {
                Spacer(modifier = Modifier.height(4.dp))
                NestedBranchBox(
                    label = "循环体 (${step.bodySteps.size})",
                    barColor = Color(0xFF6A1B9A),
                    steps = step.bodySteps,
                    depth = depth + 1,
                    onEdit = onEdit,
                    onToggle = onToggle,
                    onMove = onMove,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                    onAddChild = onAddChild,
                    onAddHere = { onAddChild(step.id, BranchSlot.LOOP_BODY) }
                )
            }
        }
    }
}

@Composable
private fun NestedBranchBox(
    label: String,
    barColor: Color,
    steps: List<FlowStep>,
    depth: Int,
    onEdit: (FlowStep) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddChild: (String?, BranchSlot) -> Unit,
    onAddHere: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = barColor,
            fontWeight = FontWeight.SemiBold
        )
        StepListSection(
            steps = steps,
            depth = depth,
            onEdit = onEdit,
            onToggle = onToggle,
            onMove = onMove,
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            onAddChild = onAddChild
        )
        OutlinedButton(
            onClick = onAddHere,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("  添加步骤", style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun stepSummaryText(step: FlowStep): String = when (step) {
    is FlowStep.PullToRefreshStep -> "从 Y=${String.format("%.2f", step.startYRatio)} 下拉到 ${String.format("%.2f", step.endYRatio)}，等待 ${step.waitAfterMs}ms"
    is FlowStep.ClickTargetStep -> "${step.target.summary()} · 超时 ${step.timeoutMs}ms"
    is FlowStep.TapCoordStep -> "坐标 (${String.format("%.2f", step.xRatio)}, ${String.format("%.2f", step.yRatio)})"
    is FlowStep.SwipeStep -> "(${String.format("%.2f", step.startXRatio)}, ${String.format("%.2f", step.startYRatio)}) → (${String.format("%.2f", step.endXRatio)}, ${String.format("%.2f", step.endYRatio)})"
    is FlowStep.InputTextStep -> "输入「${step.text}」"
    is FlowStep.GlobalActionStep -> "按键：${step.action.label}"
    is FlowStep.DelayStep -> "${step.minMs}~${step.maxMs}ms"
    is FlowStep.WaitForConditionStep -> "${step.condition.summary()} · 最多等 ${step.timeoutMs}ms"
    is FlowStep.IfBranchStep -> "如果 ${step.condition.summary()}"
    is FlowStep.LoopStep -> when (step.mode) {
        LoopMode.FIXED_COUNT -> "固定循环 ${step.maxIterations} 次"
        LoopMode.INFINITE -> "无限循环（直到跳出/停止）"
        LoopMode.WHILE_CONDITION -> "当 ${step.condition.summary()} 时循环（最多 ${step.maxIterations} 次）"
        LoopMode.UNTIL_CONDITION -> "直到 ${step.condition.summary()} 停止（最多 ${step.maxIterations} 次）"
    }
    is FlowStep.BreakLoopStep -> "退出当前循环"
    is FlowStep.StopFlowStep -> "立即终止整个流程"
    is FlowStep.SetVariableStep -> "${step.varName} ${step.op.label} ${step.value}"
    is FlowStep.LaunchAppStep -> "包名：${step.packageName.ifBlank { "未填写" }}"
    is FlowStep.ToastLogStep -> step.message.ifBlank { "(空提示)" }
}

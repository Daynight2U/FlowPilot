package com.flowpilot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flowpilot.app.engine.ColorMatcher
import com.flowpilot.app.model.CompareOp
import com.flowpilot.app.model.FlowCondition
import com.flowpilot.app.model.NormalizedRect
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TargetType
import com.flowpilot.app.model.TextMatchMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetEditorSection(
    target: TargetSpec,
    onChange: (TargetSpec) -> Unit,
    lastPickedSample: PickedSample?,
    savedTemplates: List<String>,
    title: String = "识别目标"
) {
    var useRoi by remember(target.roi != null) { mutableStateOf(target.roi != null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (lastPickedSample != null) {
                TextButton(
                    onClick = { onChange(lastPickedSample.target) }
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  填入拾取参数", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TargetType.entries.forEach { mode ->
                FilterChip(
                    selected = target.type == mode,
                    onClick = { onChange(target.copy(type = mode)) },
                    label = { Text(mode.label) }
                )
            }
        }

        when (target.type) {
            TargetType.AUTO_TEXT -> {
                OutlinedTextField(
                    value = target.text,
                    onValueChange = { onChange(target.copy(text = it)) },
                    label = { Text("目标文字（控件优先，未找到自动 OCR）") },
                    placeholder = { Text("例如：0元租、无保障、先享后付") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "优先无障碍控件识别，未找到时自动回退离线屏幕 OCR（适合 WebView / H5 / 悠悠有品等页面）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MatchModeRow(
                    selected = target.matchMode,
                    onSelect = { onChange(target.copy(matchMode = it)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = target.viewId,
                        onValueChange = { onChange(target.copy(viewId = it)) },
                        label = { Text("控件 ID（可选）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = target.index.toString(),
                        onValueChange = { onChange(target.copy(index = it.toIntOrNull()?.coerceAtLeast(0) ?: 0)) },
                        label = { Text("序号") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                }
            }

            TargetType.UI_NODE -> {
                OutlinedTextField(
                    value = target.text,
                    onValueChange = { onChange(target.copy(text = it)) },
                    label = { Text("控件文字 / 描述") },
                    placeholder = { Text("例如：立即抢购、确认") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                MatchModeRow(
                    selected = target.matchMode,
                    onSelect = { onChange(target.copy(matchMode = it)) }
                )
                OutlinedTextField(
                    value = target.viewId,
                    onValueChange = { onChange(target.copy(viewId = it)) },
                    label = { Text("控件 ID（可选）") },
                    placeholder = { Text("如 com.example:id/btn_ok") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = target.className,
                        onValueChange = { onChange(target.copy(className = it)) },
                        label = { Text("类名（可选）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = target.index.toString(),
                        onValueChange = { onChange(target.copy(index = it.toIntOrNull()?.coerceAtLeast(0) ?: 0)) },
                        label = { Text("序号") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = target.clickableOnly,
                        onCheckedChange = { onChange(target.copy(clickableOnly = it)) }
                    )
                    Text("仅匹配可点击控件", style = MaterialTheme.typography.bodySmall)
                }
            }

            TargetType.OCR_TEXT -> {
                OutlinedTextField(
                    value = target.text,
                    onValueChange = { onChange(target.copy(text = it)) },
                    label = { Text("屏幕 OCR 目标文字（支持中英文）") },
                    placeholder = { Text("例如：领取奖励、确定") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                MatchModeRow(
                    selected = target.matchMode,
                    onSelect = { onChange(target.copy(matchMode = it)) }
                )
                OutlinedTextField(
                    value = target.index.toString(),
                    onValueChange = { onChange(target.copy(index = it.toIntOrNull()?.coerceAtLeast(0) ?: 0)) },
                    label = { Text("多个结果时取第几个（从 0 开始）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            TargetType.COLOR -> {
                val previewInt = ColorMatcher.parseHexColor(target.colorHex) ?: 0xFFFF4081.toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(previewInt), RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    )
                    OutlinedTextField(
                        value = target.colorHex,
                        onValueChange = { onChange(target.copy(colorHex = it)) },
                        label = { Text("颜色 Hex") },
                        placeholder = { Text("#FF5722") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = target.colorTolerance.toString(),
                        onValueChange = {
                            onChange(target.copy(colorTolerance = it.toIntOrNull()?.coerceIn(0, 255) ?: 18))
                        },
                        label = { Text("容差 (0~255)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = target.minMatchPixels.toString(),
                        onValueChange = {
                            onChange(target.copy(minMatchPixels = it.toIntOrNull()?.coerceAtLeast(1) ?: 6))
                        },
                        label = { Text("最少像素数") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            TargetType.IMAGE_TEMPLATE -> {
                OutlinedTextField(
                    value = target.templateName,
                    onValueChange = { onChange(target.copy(templateName = it)) },
                    label = { Text("模板名称") },
                    placeholder = { Text("先到「工具」或悬浮窗截屏裁剪") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (savedTemplates.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        savedTemplates.forEach { tpl ->
                            FilterChip(
                                selected = target.templateName == tpl,
                                onClick = { onChange(target.copy(templateName = tpl)) },
                                label = { Text(tpl) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = target.imageThreshold.toString(),
                    onValueChange = {
                        onChange(target.copy(imageThreshold = it.toFloatOrNull()?.coerceIn(0.4f, 0.99f) ?: 0.85f))
                    },
                    label = { Text("相似度阈值 (0.4 ~ 0.99)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("限定识别区域 (ROI 比例 0~1)", style = MaterialTheme.typography.bodySmall)
            Switch(
                checked = useRoi,
                onCheckedChange = { checked ->
                    useRoi = checked
                    onChange(target.copy(roi = if (checked) target.roi ?: NormalizedRect(0f, 0f, 1f, 1f) else null))
                }
            )
        }
        if (useRoi) {
            val roi = target.roi ?: NormalizedRect()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RatioField("左", roi.left, Modifier.weight(1f)) {
                    onChange(target.copy(roi = roi.copy(left = it)))
                }
                RatioField("上", roi.top, Modifier.weight(1f)) {
                    onChange(target.copy(roi = roi.copy(top = it)))
                }
                RatioField("右", roi.right, Modifier.weight(1f)) {
                    onChange(target.copy(roi = roi.copy(right = it)))
                }
                RatioField("下", roi.bottom, Modifier.weight(1f)) {
                    onChange(target.copy(roi = roi.copy(bottom = it)))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchModeRow(
    selected: TextMatchMode,
    onSelect: (TextMatchMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TextMatchMode.entries.forEach { mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                label = { Text(mode.label) }
            )
        }
    }
}

@Composable
fun RatioField(
    label: String,
    value: Float,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit
) {
    var text by remember(value) { mutableStateOf(String.format("%.2f", value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toFloatOrNull()?.let { parsed ->
                onChange(parsed.coerceIn(0f, 1f))
            }
        },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConditionEditorSection(
    condition: FlowCondition,
    onChange: (FlowCondition) -> Unit,
    lastPickedSample: PickedSample?,
    savedTemplates: List<String>,
    allowComposite: Boolean = true,
    title: String = "判断条件"
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = condition is FlowCondition.TargetExists,
                onClick = {
                    val prevTarget = (condition as? FlowCondition.TargetNotExists)?.target ?: TargetSpec()
                    onChange(FlowCondition.TargetExists(prevTarget))
                },
                label = { Text("出现目标") }
            )
            FilterChip(
                selected = condition is FlowCondition.TargetNotExists,
                onClick = {
                    val prevTarget = (condition as? FlowCondition.TargetExists)?.target ?: TargetSpec()
                    onChange(FlowCondition.TargetNotExists(prevTarget))
                },
                label = { Text("未出现目标") }
            )
            FilterChip(
                selected = condition is FlowCondition.InApp,
                onClick = { onChange(FlowCondition.InApp()) },
                label = { Text("处于应用") }
            )
            FilterChip(
                selected = condition is FlowCondition.VariableCompare,
                onClick = { onChange(FlowCondition.VariableCompare()) },
                label = { Text("变量比较") }
            )
            if (allowComposite) {
                FilterChip(
                    selected = condition is FlowCondition.AllOf,
                    onClick = {
                        onChange(FlowCondition.AllOf(listOf(FlowCondition.TargetExists())))
                    },
                    label = { Text("全部满足(AND)") }
                )
                FilterChip(
                    selected = condition is FlowCondition.AnyOf,
                    onClick = {
                        onChange(FlowCondition.AnyOf(listOf(FlowCondition.TargetExists())))
                    },
                    label = { Text("任一满足(OR)") }
                )
            }
        }

        when (condition) {
            is FlowCondition.TargetExists -> {
                TargetEditorSection(
                    target = condition.target,
                    onChange = { onChange(condition.copy(target = it)) },
                    lastPickedSample = lastPickedSample,
                    savedTemplates = savedTemplates,
                    title = "检测出现以下目标"
                )
            }

            is FlowCondition.TargetNotExists -> {
                TargetEditorSection(
                    target = condition.target,
                    onChange = { onChange(condition.copy(target = it)) },
                    lastPickedSample = lastPickedSample,
                    savedTemplates = savedTemplates,
                    title = "检测未出现以下目标"
                )
            }

            is FlowCondition.InApp -> {
                OutlinedTextField(
                    value = condition.packageName,
                    onValueChange = { onChange(condition.copy(packageName = it)) },
                    label = { Text("应用包名（支持包含匹配）") },
                    placeholder = { Text("例如：com.tencent.mm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is FlowCondition.VariableCompare -> {
                OutlinedTextField(
                    value = condition.varName,
                    onValueChange = { onChange(condition.copy(varName = it)) },
                    label = { Text("变量名") },
                    placeholder = { Text("例如：hits / _loopIndex") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompareOp.entries.forEach { op ->
                        FilterChip(
                            selected = condition.op == op,
                            onClick = { onChange(condition.copy(op = op)) },
                            label = { Text(op.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = condition.expected,
                    onValueChange = { onChange(condition.copy(expected = it)) },
                    label = { Text("比较目标值") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is FlowCondition.AllOf -> {
                CompositeConditionList(
                    children = condition.conditions,
                    onUpdate = { onChange(condition.copy(conditions = it)) },
                    lastPickedSample = lastPickedSample,
                    savedTemplates = savedTemplates,
                    label = "全部满足（且）"
                )
            }

            is FlowCondition.AnyOf -> {
                CompositeConditionList(
                    children = condition.conditions,
                    onUpdate = { onChange(condition.copy(conditions = it)) },
                    lastPickedSample = lastPickedSample,
                    savedTemplates = savedTemplates,
                    label = "任一满足（或）"
                )
            }
        }
    }
}

@Composable
private fun CompositeConditionList(
    children: List<FlowCondition>,
    onUpdate: (List<FlowCondition>) -> Unit,
    lastPickedSample: PickedSample?,
    savedTemplates: List<String>,
    label: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        children.forEachIndexed { idx, child ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("子条件 #${idx + 1}", style = MaterialTheme.typography.labelMedium)
                        IconButton(
                            onClick = { onUpdate(children.filterIndexed { i, _ -> i != idx }) }
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除子条件", modifier = Modifier.size(18.dp))
                        }
                    }
                    ConditionEditorSection(
                        condition = child,
                        onChange = { nextChild ->
                            onUpdate(children.toMutableList().apply { set(idx, nextChild) })
                        },
                        lastPickedSample = lastPickedSample,
                        savedTemplates = savedTemplates,
                        allowComposite = false,
                        title = ""
                    )
                }
            }
        }
        OutlinedButton(
            onClick = { onUpdate(children + FlowCondition.TargetExists()) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("  添加子条件")
        }
    }
}

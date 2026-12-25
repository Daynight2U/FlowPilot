package com.flowpilot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.PresetTemplates
import com.flowpilot.app.model.StepTreeOps

@Composable
fun FlowListScreen(
    flows: List<AutomationFlow>,
    activeFlowId: String?,
    accessibilityGranted: Boolean,
    overlayGranted: Boolean,
    captureGranted: Boolean,
    onRequestAccessibility: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestCapture: () -> Unit,
    onCreateBlank: () -> Unit,
    onImportPreset: (AutomationFlow) -> Unit,
    onImportJson: (String) -> Result<List<AutomationFlow>>,
    onExportJson: (AutomationFlow) -> String,
    onSelectActive: (String) -> Unit,
    onRunFlow: (AutomationFlow) -> Unit,
    onEditFlow: (AutomationFlow) -> Unit,
    onDuplicateFlow: (String) -> Unit,
    onDeleteFlow: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showPresetDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var pendingExportJson by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PermissionStatusCard(
                accessibilityGranted = accessibilityGranted,
                overlayGranted = overlayGranted,
                captureGranted = captureGranted,
                onRequestAccessibility = onRequestAccessibility,
                onRequestOverlay = onRequestOverlay,
                onRequestCapture = onRequestCapture
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCreateBlank,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  新建")
                }
                OutlinedButton(
                    onClick = { showPresetDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  模板")
                }
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  导入")
                }
            }
        }

        if (flows.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "暂无流程，点击上方「新建」或「模板」快速开始。",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(flows, key = { it.id }) { flow ->
                val isActive = flow.id == activeFlowId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectActive(flow.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = flow.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (flow.description.isNotBlank()) {
                                    Text(
                                        text = flow.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "共 ${StepTreeOps.countSteps(flow.steps)} 步" +
                                        if (isActive) " · 当前悬浮窗默认流程" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = { onRunFlow(flow) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("  运行")
                            }
                            Row {
                                IconButton(onClick = { onEditFlow(flow) }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "编辑")
                                }
                                IconButton(onClick = { onDuplicateFlow(flow.id) }) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "复制")
                                }
                                IconButton(
                                    onClick = {
                                        pendingExportJson = flow.name to onExportJson(flow)
                                    }
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "导出 JSON")
                                }
                                IconButton(onClick = { onDeleteFlow(flow.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPresetDialog) {
        AlertDialog(
            onDismissRequest = { showPresetDialog = false },
            title = { Text("导入内置预设模板") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PresetTemplates.all().forEach { tpl ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onImportPreset(tpl)
                                    showPresetDialog = false
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(tpl.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    tpl.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("导入流程 JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("粘贴单个流程或全部备份 JSON：", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        placeholder = { Text("{ ... }") }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportJson(importText)
                            .onSuccess { list ->
                                onShowMessage("成功导入 ${list.size} 条流程")
                                importText = ""
                                showImportDialog = false
                            }
                            .onFailure { err ->
                                onShowMessage("导入失败：${err.message}")
                            }
                    }
                ) { Text("导入") }
            }
        )
    }

    pendingExportJson?.let { (name, json) ->
        AlertDialog(
            onDismissRequest = { pendingExportJson = null },
            title = { Text("导出：$name") },
            text = {
                OutlinedTextField(
                    value = json,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingExportJson = null }) { Text("关闭") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(json))
                        onShowMessage("已复制 JSON 到剪贴板")
                        pendingExportJson = null
                    }
                ) { Text("复制 JSON") }
            }
        )
    }
}

@Composable
private fun PermissionStatusCard(
    accessibilityGranted: Boolean,
    overlayGranted: Boolean,
    captureGranted: Boolean,
    onRequestAccessibility: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestCapture: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("运行权限检查", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            PermissionRow(
                label = "无障碍服务（必需：点击/滑动/控件识别）",
                granted = accessibilityGranted,
                onAction = onRequestAccessibility
            )
            PermissionRow(
                label = "悬浮窗权限（悬浮控台/拾取控件/取点取色）",
                granted = overlayGranted,
                onAction = onRequestOverlay
            )
            PermissionRow(
                label = "屏幕视觉捕获（OCR / 找色 / 找图模板）",
                granted = captureGranted,
                onAction = onRequestCapture
            )
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (granted) Color(0xFF00897B) else Color(0xFFEF6C00),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        if (!granted) {
            TextButton(onClick = onAction) {
                Text("去开启")
            }
        } else {
            Text("已就绪", style = MaterialTheme.typography.labelSmall, color = Color(0xFF00897B))
        }
    }
}

package com.flowpilot.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowpilot.app.FlowPilotApp
import com.flowpilot.app.TemplateCropActivity
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.service.FlowAccessibilityService
import com.flowpilot.app.service.ScreenCaptureService
import kotlinx.coroutines.launch

@Composable
fun ToolsScreen(
    templates: List<String>,
    lastPickedSample: PickedSample?,
    onRefreshTemplates: () -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onExportAllJson: () -> String,
    onImportJson: (String) -> Result<List<AutomationFlow>>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bmp != null) {
                FlowPilotApp.instance.pendingCropBitmap = bmp
                context.startActivity(Intent(context, TemplateCropActivity::class.java))
            } else {
                onShowMessage("无法读取所选图片")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("最近一次悬浮窗拾取结果", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (lastPickedSample == null) {
                        Text(
                            "暂无记录。打开悬浮窗后可使用「拾取控件」「取点/取色」「截屏找图」，回到编辑器即可一键填入参数。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(lastPickedSample.summary, style = MaterialTheme.typography.bodyMedium)
                        val detail = buildString {
                            if (lastPickedSample.xRatio != null && lastPickedSample.yRatio != null) {
                                append("坐标比例 (${String.format("%.3f", lastPickedSample.xRatio)}, ${String.format("%.3f", lastPickedSample.yRatio)})  ")
                            }
                            if (!lastPickedSample.colorHex.isNullOrBlank()) {
                                append("色值 ${lastPickedSample.colorHex}")
                            }
                        }
                        if (detail.isNotBlank()) {
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("找图模板管理", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val bmp = ScreenCaptureService.captureBitmap()
                                        ?: FlowAccessibilityService.instance?.captureScreenBitmap()
                                    if (bmp != null) {
                                        FlowPilotApp.instance.pendingCropBitmap = bmp
                                        context.startActivity(Intent(context, TemplateCropActivity::class.java))
                                    } else {
                                        onShowMessage("截图失败，请先开启屏幕视觉权限或改用「相册选图」")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  截屏裁剪")
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { imagePicker.launch("image/*") }
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  相册选图")
                        }
                    }
                }
            }
        }

        if (templates.isEmpty()) {
            item {
                Text(
                    "还没有保存任何找图模板。建议在悬浮窗切换到目标 App/游戏后点「截屏找图」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
            items(templates, key = { it }) { name ->
                val bmp = remember(name) { FlowPilotApp.instance.templateStorage.loadTemplate(name) }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(54.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (bmp != null) {
                                Text(
                                    "${bmp.width} × ${bmp.height} px",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                onDeleteTemplate(name)
                                onRefreshTemplates()
                            }
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除模板")
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("配置备份与恢复", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val json = onExportAllJson()
                                clipboard.setText(AnnotatedString(json))
                                onShowMessage("已复制全部流程 JSON 到剪贴板")
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  导出全部")
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { showImportDialog = true }
                        ) {
                            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  导入 JSON")
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("导入流程 JSON") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    placeholder = { Text("粘贴单个或全部流程 JSON") }
                )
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
}

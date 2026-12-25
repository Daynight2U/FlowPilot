package com.flowpilot.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TargetType
import com.flowpilot.app.ui.theme.FlowPilotTheme
import kotlin.math.abs
import kotlin.math.min

class TemplateCropActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialBitmap = FlowPilotApp.instance.pendingCropBitmap

        setContent {
            FlowPilotTheme {
                TemplateCropScreen(
                    initialBitmap = initialBitmap,
                    loadUriBitmap = { uri -> decodeBitmapFromUri(uri) },
                    onSave = { name, cropped ->
                        val result = FlowPilotApp.instance.templateStorage.saveTemplate(name, cropped)
                        result.onSuccess { savedName ->
                            FlowPilotApp.instance.flowRepository.setLastPickedSample(
                                PickedSample(
                                    target = TargetSpec(
                                        type = TargetType.IMAGE_TEMPLATE,
                                        templateName = savedName,
                                        imageThreshold = 0.85f
                                    ),
                                    summary = "找图模板:$savedName"
                                )
                            )
                            Toast.makeText(this, "模板已保存：$savedName", Toast.LENGTH_SHORT).show()
                            FlowPilotApp.instance.pendingCropBitmap = null
                            finish()
                        }.onFailure { err ->
                            Toast.makeText(this, "保存失败：${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClose = {
                        FlowPilotApp.instance.pendingCropBitmap = null
                        finish()
                    }
                )
            }
        }
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? = runCatching {
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateCropScreen(
    initialBitmap: Bitmap?,
    loadUriBitmap: (Uri) -> Bitmap?,
    onSave: (String, Bitmap) -> Unit,
    onClose: () -> Unit
) {
    var bitmap by remember { mutableStateOf(initialBitmap) }
    var templateName by remember { mutableStateOf("tpl_${System.currentTimeMillis() % 100000}") }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            bitmap = loadUriBitmap(uri)
            dragStart = null
            dragEnd = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("框选并保存找图模板") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                },
                actions = {
                    IconButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "从相册选择")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = templateName,
                onValueChange = { templateName = it },
                label = { Text("模板名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "在下方图片上拖动手指框选要识别的小图标或按钮区域",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF151822)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp == null) {
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Text("  从相册选择截图进行裁剪")
                    }
                } else {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(bmp) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        dragStart = offset
                                        dragEnd = offset
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        dragEnd = change.position
                                    }
                                )
                            }
                    ) {
                        val scale = min(
                            size.width / bmp.width.toFloat(),
                            size.height / bmp.height.toFloat()
                        )
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val left = (size.width - drawW) / 2f
                        val top = (size.height - drawH) / 2f

                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(left.toInt(), top.toInt()),
                            dstSize = IntSize(drawW.toInt().coerceAtLeast(1), drawH.toInt().coerceAtLeast(1))
                        )

                        val s = dragStart
                        val e = dragEnd
                        if (s != null && e != null) {
                            val rx = min(s.x, e.x)
                            val ry = min(s.y, e.y)
                            val rw = abs(e.x - s.x)
                            val rh = abs(e.y - s.y)
                            drawRect(
                                color = Color(0x4400E5FF),
                                topLeft = Offset(rx, ry),
                                size = Size(rw, rh)
                            )
                            drawRect(
                                color = Color(0xFF00E5FF),
                                topLeft = Offset(rx, ry),
                                size = Size(rw, rh),
                                style = Stroke(width = 3f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        dragStart = null
                        dragEnd = null
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("重选区域")
                }
                Button(
                    enabled = bitmap != null && dragStart != null && dragEnd != null && canvasSize.width > 0,
                    onClick = {
                        val bmp = bitmap ?: return@Button
                        val s = dragStart ?: return@Button
                        val e = dragEnd ?: return@Button
                        val scale = min(
                            canvasSize.width / bmp.width.toFloat(),
                            canvasSize.height / bmp.height.toFloat()
                        )
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val offsetX = (canvasSize.width - drawW) / 2f
                        val offsetY = (canvasSize.height - drawH) / 2f

                        val x1 = ((min(s.x, e.x) - offsetX) / scale).toInt().coerceIn(0, bmp.width - 1)
                        val y1 = ((min(s.y, e.y) - offsetY) / scale).toInt().coerceIn(0, bmp.height - 1)
                        val x2 = ((maxOf(s.x, e.x) - offsetX) / scale).toInt().coerceIn(x1 + 1, bmp.width)
                        val y2 = ((maxOf(s.y, e.y) - offsetY) / scale).toInt().coerceIn(y1 + 1, bmp.height)

                        val cw = (x2 - x1).coerceAtLeast(8).coerceAtMost(bmp.width - x1)
                        val ch = (y2 - y1).coerceAtLeast(8).coerceAtMost(bmp.height - y1)
                        val cropped = Bitmap.createBitmap(bmp, x1, y1, cw, ch)
                        onSave(templateName, cropped)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Text("  保存模板")
                }
            }
        }
    }
}

package com.flowpilot.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.flowpilot.app.FlowPilotApp
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.service.FloatingOverlayService
import com.flowpilot.app.service.FlowAccessibilityService
import com.flowpilot.app.service.ScreenCaptureService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = remember { FlowPilotApp.instance }

    val flows by app.flowRepository.flows.collectAsState()
    val activeFlowId by app.flowRepository.activeFlowId.collectAsState()
    val lastPickedSample by app.flowRepository.lastPickedSample.collectAsState()
    val runnerSnapshot by app.flowRunner.snapshot.collectAsState()
    val logs by app.flowRunner.logs.collectAsState()

    val accessibilityConnected by FlowAccessibilityService.isConnected.collectAsState()
    val captureActive by ScreenCaptureService.isActive.collectAsState()
    val overlayRunning by FloatingOverlayService.isRunning.collectAsState()

    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var savedTemplates by remember { mutableStateOf(app.templateStorage.listTemplates()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingFlow by remember { mutableStateOf<AutomationFlow?>(null) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenCaptureService.start(context, result.resultCode, result.data!!)
            Toast.makeText(context, "屏幕视觉权限已开启", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "未授予屏幕捕获权限", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                savedTemplates = app.templateStorage.listTemplates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openAccessibilitySettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        Toast.makeText(context, "请在列表中开启「FlowPilot 智控流」", Toast.LENGTH_LONG).show()
    }

    val openOverlaySettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(intent) }
    }

    val requestCapturePermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(mgr.createScreenCaptureIntent())
    }

    val toggleOverlay: () -> Unit = {
        if (!Settings.canDrawOverlays(context)) {
            openOverlaySettings()
        } else if (overlayRunning) {
            FloatingOverlayService.stop(context)
        } else {
            FloatingOverlayService.start(context)
            Toast.makeText(context, "悬浮窗已开启，可切到目标 App 使用", Toast.LENGTH_SHORT).show()
        }
    }

    val startFlowSafely: (AutomationFlow) -> Unit = { flow ->
        app.flowRepository.setActiveFlow(flow.id)
        if (!accessibilityConnected) {
            openAccessibilitySettings()
        } else {
            app.flowRunner.start(flow)
            selectedTab = 2
            if (Settings.canDrawOverlays(context) && !overlayRunning) {
                FloatingOverlayService.start(context)
            }
        }
    }

    val currentEditing = editingFlow
    if (currentEditing != null) {
        FlowEditorScreen(
            initialFlow = currentEditing,
            lastPickedSample = lastPickedSample,
            savedTemplates = savedTemplates,
            onBack = { editingFlow = null },
            onSave = { updated ->
                app.flowRepository.upsertFlow(updated)
                Toast.makeText(context, "流程已保存", Toast.LENGTH_SHORT).show()
            },
            onRunFlow = { updated ->
                editingFlow = null
                startFlowSafely(updated)
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FlowPilot 智控流") },
                actions = {
                    IconButton(onClick = toggleOverlay) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = if (overlayRunning) "关闭悬浮窗" else "开启悬浮窗"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text("流程") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                    label = { Text("工具") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Filled.Terminal, contentDescription = null) },
                    label = { Text("日志") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> FlowListScreen(
                    flows = flows,
                    activeFlowId = activeFlowId,
                    accessibilityGranted = accessibilityConnected,
                    overlayGranted = overlayGranted,
                    captureGranted = captureActive || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && accessibilityConnected),
                    onRequestAccessibility = openAccessibilitySettings,
                    onRequestOverlay = openOverlaySettings,
                    onRequestCapture = requestCapturePermission,
                    onCreateBlank = {
                        val created = app.flowRepository.createBlankFlow()
                        editingFlow = created
                    },
                    onImportPreset = { tpl ->
                        val created = app.flowRepository.importPreset(tpl)
                        Toast.makeText(context, "已导入模板：${created.name}", Toast.LENGTH_SHORT).show()
                    },
                    onImportJson = { raw -> app.flowRepository.importFromJson(raw) },
                    onExportJson = { flow -> app.flowRepository.exportFlowJson(flow) },
                    onSelectActive = { id ->
                        app.flowRepository.setActiveFlow(id)
                        Toast.makeText(context, "已设为悬浮窗默认流程", Toast.LENGTH_SHORT).show()
                    },
                    onRunFlow = startFlowSafely,
                    onEditFlow = { flow -> editingFlow = flow },
                    onDuplicateFlow = { id -> app.flowRepository.duplicateFlow(id) },
                    onDeleteFlow = { id -> app.flowRepository.deleteFlow(id) },
                    onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                )

                1 -> ToolsScreen(
                    templates = savedTemplates,
                    lastPickedSample = lastPickedSample,
                    onRefreshTemplates = { savedTemplates = app.templateStorage.listTemplates() },
                    onDeleteTemplate = { name -> app.templateStorage.deleteTemplate(name) },
                    onExportAllJson = { app.flowRepository.exportAllJson() },
                    onImportJson = { raw -> app.flowRepository.importFromJson(raw) },
                    onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                )

                2 -> LogsScreen(
                    snapshot = runnerSnapshot,
                    logs = logs,
                    onStartActive = {
                        val target = app.flowRepository.getFlowById(activeFlowId) ?: flows.firstOrNull()
                        if (target != null) {
                            startFlowSafely(target)
                        } else {
                            Toast.makeText(context, "请先创建流程", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPause = { app.flowRunner.pause() },
                    onResume = { app.flowRunner.resume() },
                    onStop = { app.flowRunner.stop() },
                    onClearLogs = { app.flowRunner.clearLogs() },
                    onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                )
            }
        }
    }
}

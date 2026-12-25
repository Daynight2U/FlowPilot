package com.flowpilot.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.flowpilot.app.FlowPilotApp
import com.flowpilot.app.TemplateCropActivity
import com.flowpilot.app.engine.ColorMatcher
import com.flowpilot.app.engine.NodeMatcher
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.RunnerStatus
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TargetType
import com.flowpilot.app.model.TextMatchMode
import com.flowpilot.app.model.UiNodeSnapshot
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FloatingOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var rootView: LinearLayout? = null
    private var rootParams: WindowManager.LayoutParams? = null
    private var expandedPanel: LinearLayout? = null
    private var bubbleView: TextView? = null
    private var statusText: TextView? = null
    private var flowTitleText: TextView? = null
    private var logTickerText: TextView? = null
    private var playPauseBtn: Button? = null

    private var pickerOverlay: LinearLayout? = null
    private var crosshairOverlay: LinearLayout? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var crosshairInfoText: TextView? = null
    private var crosshairBitmap: Bitmap? = null

    private var isExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        _isRunning.value = true
        buildControlOverlay()
        observeRunnerState()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun roundedBg(color: Int, radiusDp: Int = 14, strokeColor: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }

    private fun buildControlOverlay() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val bubble = TextView(this).apply {
            text = "控"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            background = roundedBg(Color.parseColor("#E63949AB"), 24, Color.parseColor("#80FFFFFF"))
            val size = dp(46)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }
        bubbleView = bubble

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = roundedBg(Color.parseColor("#EB1E2235"), 16, Color.parseColor("#5580CBC4"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        expandedPanel = panel

        val title = TextView(this).apply {
            text = "FlowPilot 悬浮控台"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 0, 0, dp(2))
        }
        flowTitleText = title

        val status = TextView(this).apply {
            text = "状态：空闲"
            setTextColor(Color.parseColor("#80CBC4"))
            textSize = 11f
        }
        statusText = status

        val ticker = TextView(this).apply {
            text = "暂无日志"
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 10f
            maxLines = 2
            setPadding(0, dp(2), 0, dp(6))
        }
        logTickerText = ticker

        val runRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val btnPlayPause = actionButton("运行", "#00897B") {
            val app = FlowPilotApp.instance
            val runner = app.flowRunner
            when (runner.snapshot.value.status) {
                RunnerStatus.RUNNING -> runner.pause()
                RunnerStatus.PAUSED -> runner.resume()
                else -> {
                    val activeFlow = app.flowRepository.getFlowById(app.flowRepository.activeFlowId.value)
                        ?: app.flowRepository.flows.value.firstOrNull()
                    if (activeFlow != null) {
                        runner.start(activeFlow)
                    } else {
                        Toast.makeText(this, "请先创建流程", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        playPauseBtn = btnPlayPause

        val btnStop = actionButton("停止", "#D32F2F") {
            FlowPilotApp.instance.flowRunner.stop()
        }
        runRow.addView(btnPlayPause, weightParams())
        runRow.addView(spaceView(6))
        runRow.addView(btnStop, weightParams())

        val inspectRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }

        val btnPickNode = actionButton("拾取控件", "#3949AB") {
            openNodePickerOverlay()
        }
        val btnPickPoint = actionButton("取点/取色", "#5E35B1") {
            openCrosshairPicker()
        }
        inspectRow.addView(btnPickNode, weightParams())
        inspectRow.addView(spaceView(6))
        inspectRow.addView(btnPickPoint, weightParams())

        val utilRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }

        val btnCrop = actionButton("截屏找图", "#0277BD") {
            triggerTemplateCrop()
        }
        val btnClose = actionButton("关闭", "#455A64") {
            stopSelf()
        }
        utilRow.addView(btnCrop, weightParams())
        utilRow.addView(spaceView(6))
        utilRow.addView(btnClose, weightParams())

        panel.addView(title)
        panel.addView(status)
        panel.addView(ticker)
        panel.addView(runRow)
        panel.addView(inspectRow)
        panel.addView(utilRow)

        container.addView(bubble)
        container.addView(panel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(180)
        }

        attachDragAndClick(bubble, params) {
            isExpanded = !isExpanded
            panel.visibility = if (isExpanded) View.VISIBLE else View.GONE
            bubble.text = if (isExpanded) "收" else "控"
        }

        rootView = container
        rootParams = params
        windowManager.addView(container, params)
    }

    private fun actionButton(label: String, hexColor: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor(hexColor), 10)
            minimumHeight = 0
            minHeight = dp(32)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener { onClick() }
        }

    private fun weightParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun spaceView(widthDp: Int): View =
        View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
        }

    private fun attachDragAndClick(
        target: View,
        params: WindowManager.LayoutParams,
        onClick: () -> Unit
    ) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    rootView?.let { runCatching { windowManager.updateViewLayout(it, params) } }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun observeRunnerState() {
        val app = FlowPilotApp.instance
        scope.launch {
            app.flowRunner.snapshot.collect { snap ->
                val activeFlow = app.flowRepository.getFlowById(app.flowRepository.activeFlowId.value)
                flowTitleText?.text = activeFlow?.name?.take(16) ?: "FlowPilot 悬浮控台"
                statusText?.text = "状态：${snap.status.label}" +
                    if (snap.currentStepName.isNotBlank()) " · ${snap.currentStepName.take(12)}" else ""
                playPauseBtn?.text = when (snap.status) {
                    RunnerStatus.RUNNING -> "暂停"
                    RunnerStatus.PAUSED -> "继续"
                    else -> "运行"
                }
            }
        }
        scope.launch {
            app.flowRunner.logs.collect { list ->
                val last = list.lastOrNull()
                logTickerText?.text = if (last != null) {
                    "[${last.level.label}] ${last.message}"
                } else {
                    "暂无日志"
                }
            }
        }
    }

    private fun openNodePickerOverlay() {
        val service = FlowAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, "请先开启无障碍服务", Toast.LENGTH_SHORT).show()
            return
        }
        removePickerOverlay()

        val nodes = NodeMatcher.snapshotInteractiveNodes(service, packageName)
        if (nodes.isEmpty()) {
            Toast.makeText(this, "未检测到可读控件（游戏/WebView 请改用 OCR 或找图）", Toast.LENGTH_SHORT).show()
            return
        }

        val dm = resources.displayMetrics
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#F0191C2B"), 16, Color.parseColor("#8080CBC4"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val header = TextView(this).apply {
            text = "点击选择要拾取的控件（共 ${nodes.size} 个）"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 0, 0, dp(6))
        }
        wrapper.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (dm.heightPixels * 0.45f).toInt()
            )
        }
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        for (node in nodes) {
            listLayout.addView(createNodeItemView(node))
        }
        scroll.addView(listLayout)
        wrapper.addView(scroll)

        val closeBtn = actionButton("取消", "#455A64") {
            removePickerOverlay()
        }
        wrapper.addView(
            closeBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        )

        val params = WindowManager.LayoutParams(
            (dm.widthPixels * 0.88f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        pickerOverlay = wrapper
        windowManager.addView(wrapper, params)
    }

    private fun createNodeItemView(node: UiNodeSnapshot): View {
        val dm = resources.displayMetrics
        val cxRatio = ((node.left + node.right) / 2f / dm.widthPixels.coerceAtLeast(1)).coerceIn(0f, 1f)
        val cyRatio = ((node.top + node.bottom) / 2f / dm.heightPixels.coerceAtLeast(1)).coerceIn(0f, 1f)
        val tv = TextView(this).apply {
            text = "${node.displayLabel()}\n包名:${node.packageName.substringAfterLast('.')}  位置:(${String.format("%.2f", cxRatio)}, ${String.format("%.2f", cyRatio)})"
            setTextColor(Color.parseColor("#ECEFF1"))
            textSize = 11f
            background = roundedBg(Color.parseColor("#33FFFFFF"), 10)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setOnClickListener {
                val chosenText = node.text.ifBlank { node.contentDescription }
                val target = TargetSpec(
                    type = TargetType.UI_NODE,
                    text = chosenText,
                    matchMode = TextMatchMode.CONTAINS,
                    viewId = node.viewId,
                    className = node.className,
                    packageName = node.packageName
                )
                FlowPilotApp.instance.flowRepository.setLastPickedSample(
                    PickedSample(
                        target = target,
                        xRatio = cxRatio,
                        yRatio = cyRatio,
                        summary = "控件 ${node.displayLabel()}"
                    )
                )
                Toast.makeText(
                    this@FloatingOverlayService,
                    "已保存控件：${node.displayLabel()}，回到编辑器可一键填入",
                    Toast.LENGTH_SHORT
                ).show()
                removePickerOverlay()
            }
        }
        return tv
    }

    private fun removePickerOverlay() {
        pickerOverlay?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        pickerOverlay = null
    }

    private fun openCrosshairPicker() {
        removeCrosshairPicker()
        scope.launch {
            rootView?.visibility = View.INVISIBLE
            delay(180L)
            crosshairBitmap = grabCurrentBitmap()
            rootView?.visibility = View.VISIBLE

            val dm = resources.displayMetrics
            val container = LinearLayout(this@FloatingOverlayService).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }

            val targetDot = TextView(this@FloatingOverlayService).apply {
                text = "✚"
                setTextColor(Color.parseColor("#FFEB3B"))
                textSize = 26f
                gravity = Gravity.CENTER
                background = roundedBg(Color.parseColor("#66000000"), 22, Color.parseColor("#FFFFEB3B"))
                val sz = dp(44)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }

            val infoCard = LinearLayout(this@FloatingOverlayService).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(Color.parseColor("#E61E2235"), 12, Color.parseColor("#80FFEB3B"))
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(dp(185), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4)
                }
            }

            val info = TextView(this@FloatingOverlayService).apply {
                setTextColor(Color.WHITE)
                textSize = 10.5f
                text = "拖动准星取点/取色"
            }
            crosshairInfoText = info

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dm.widthPixels / 2 - dp(92)
                y = dm.heightPixels / 2 - dp(22)
            }

            fun currentSampleInfo(): Triple<Float, Float, String> {
                val px = (params.x + dp(92)).coerceIn(0, dm.widthPixels - 1)
                val py = (params.y + dp(22)).coerceIn(0, dm.heightPixels - 1)
                val rx = px.toFloat() / dm.widthPixels.coerceAtLeast(1)
                val ry = py.toFloat() / dm.heightPixels.coerceAtLeast(1)
                val bmp = crosshairBitmap
                val hex = if (bmp != null && !bmp.isRecycled && px < bmp.width && py < bmp.height) {
                    ColorMatcher.formatHexColor(bmp.getPixel(px, py))
                } else {
                    "#FF4081"
                }
                return Triple(rx, ry, hex)
            }

            fun refreshLabel() {
                val (rx, ry, hex) = currentSampleInfo()
                info.text = "坐标: (${String.format("%.3f", rx)}, ${String.format("%.3f", ry)})\n颜色: $hex"
            }

            val btnRow = LinearLayout(this@FloatingOverlayService).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val btnSave = actionButton("保存", "#00897B") {
                val (rx, ry, hex) = currentSampleInfo()
                FlowPilotApp.instance.flowRepository.setLastPickedSample(
                    PickedSample(
                        target = TargetSpec(
                            type = TargetType.COLOR,
                            colorHex = hex,
                            colorTolerance = 20,
                            minMatchPixels = 6
                        ),
                        xRatio = rx,
                        yRatio = ry,
                        colorHex = hex,
                        summary = "点(${String.format("%.2f", rx)}, ${String.format("%.2f", ry)}) 色$hex"
                    )
                )
                Toast.makeText(
                    this@FloatingOverlayService,
                    "已保存坐标与色值 $hex，回到编辑器可一键填入",
                    Toast.LENGTH_SHORT
                ).show()
                removeCrosshairPicker()
            }
            val btnCancel = actionButton("取消", "#455A64") {
                removeCrosshairPicker()
            }
            btnRow.addView(btnSave, weightParams())
            btnRow.addView(spaceView(4))
            btnRow.addView(btnCancel, weightParams())

            infoCard.addView(info)
            infoCard.addView(btnRow)
            container.addView(targetDot)
            container.addView(infoCard)

            var initX = 0
            var initY = 0
            var downX = 0f
            var downY = 0f
            targetDot.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x
                        initY = params.y
                        downX = event.rawX
                        downY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initX + (event.rawX - downX).toInt()
                        params.y = initY + (event.rawY - downY).toInt()
                        runCatching { windowManager.updateViewLayout(container, params) }
                        refreshLabel()
                        true
                    }
                    else -> false
                }
            }

            crosshairOverlay = container
            crosshairParams = params
            windowManager.addView(container, params)
            refreshLabel()
        }
    }

    private fun removeCrosshairPicker() {
        crosshairOverlay?.let { runCatching { windowManager.removeView(it) } }
        crosshairOverlay = null
        crosshairParams = null
        crosshairBitmap?.let { if (!it.isRecycled) it.recycle() }
        crosshairBitmap = null
    }

    private fun triggerTemplateCrop() {
        scope.launch {
            rootView?.visibility = View.INVISIBLE
            delay(200L)
            val bitmap = grabCurrentBitmap()
            rootView?.visibility = View.VISIBLE
            if (bitmap == null) {
                Toast.makeText(
                    this@FloatingOverlayService,
                    "截图失败，请先授予屏幕视觉权限或开启无障碍服务(Android 11+)",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            FlowPilotApp.instance.pendingCropBitmap = bitmap
            val intent = Intent(this@FloatingOverlayService, TemplateCropActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    private suspend fun grabCurrentBitmap(): Bitmap? {
        val viaProjection = ScreenCaptureService.captureBitmap()
        if (viaProjection != null) return viaProjection
        val service = FlowAccessibilityService.instance ?: return null
        return service.captureScreenBitmap()
    }

    override fun onDestroy() {
        removePickerOverlay()
        removeCrosshairPicker()
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        scope.cancel()
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            context.startService(Intent(context, FloatingOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}

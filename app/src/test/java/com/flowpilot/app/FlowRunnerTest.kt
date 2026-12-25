package com.flowpilot.app

import com.flowpilot.app.engine.AutomationDriver
import com.flowpilot.app.engine.FlowRunner
import com.flowpilot.app.engine.NodeMatcher
import com.flowpilot.app.model.TextMatchMode
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.BranchSlot
import com.flowpilot.app.model.ClickStrategy
import com.flowpilot.app.model.CompareOp
import com.flowpilot.app.model.FlowCondition
import com.flowpilot.app.model.FlowJson
import com.flowpilot.app.model.FlowStep
import com.flowpilot.app.model.LoopMode
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.PresetTemplates
import com.flowpilot.app.model.StepTreeOps
import com.flowpilot.app.model.SystemKeyAction
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TargetType
import com.flowpilot.app.model.VariableOp
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAutomationDriver : AutomationDriver {
    var refreshCount = 0
    var inDetailPage = false
    var itemAppearsOnRefresh = 2
    val clickedTargets = mutableListOf<String>()
    val performedActions = mutableListOf<SystemKeyAction>()
    val toasts = mutableListOf<String>()

    override fun getScreenSize(): Pair<Int, Int> = 1080 to 2400

    override fun getCurrentPackage(): String = "com.example.demo"

    override suspend fun findTarget(target: TargetSpec): MatchHit? {
        if (target.text == "目标标题" && !inDetailPage && refreshCount >= itemAppearsOnRefresh) {
            return MatchHit(540, 800, 100, 760, 980, 840, "目标标题")
        }
        if (target.text == "详情" && inDetailPage) {
            return MatchHit(540, 200, 400, 160, 680, 240, "详情页")
        }
        if (target.text == "确认" && inDetailPage) {
            return MatchHit(540, 1800, 300, 1740, 780, 1860, "确认")
        }
        return null
    }

    override suspend fun clickTarget(
        target: TargetSpec,
        strategy: ClickStrategy,
        offsetX: Int,
        offsetY: Int,
        jitterPx: Int
    ): MatchHit? {
        val hit = findTarget(target) ?: return null
        clickedTargets.add(target.text)
        if (target.text == "目标标题") {
            inDetailPage = true
        }
        return hit
    }

    override suspend fun tapCoord(xRatio: Float, yRatio: Float, durationMs: Long, jitterPx: Int): Boolean = true

    override suspend fun swipe(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long
    ): Boolean {
        if (endYRatio > startYRatio) {
            refreshCount++
        }
        return true
    }

    override suspend fun inputText(target: TargetSpec, text: String, clearBefore: Boolean): Boolean = true

    override suspend fun performGlobalAction(action: SystemKeyAction): Boolean {
        performedActions.add(action)
        if (action == SystemKeyAction.BACK) {
            inDetailPage = false
        }
        return true
    }

    override suspend fun launchApp(packageName: String): Boolean = true

    override fun showToast(message: String) {
        toasts.add(message)
    }
}

class FlowRunnerTest {

    @Test
    fun pullRefreshThenEnterThenConfirmAndBreak() = runTest {
        val driver = FakeAutomationDriver()
        val runner = FlowRunner(driver, this)

        val flow = PresetTemplates.pullRefreshEnterAndClick()
        val fastFlow = flow.copy(
            steps = listOf(
                FlowStep.LoopStep(
                    mode = LoopMode.FIXED_COUNT,
                    maxIterations = 10,
                    bodySteps = listOf(
                        FlowStep.PullToRefreshStep(waitAfterMs = 0L),
                        FlowStep.IfBranchStep(
                            condition = FlowCondition.TargetExists(TargetSpec(text = "目标标题")),
                            thenSteps = listOf(
                                FlowStep.ClickTargetStep(target = TargetSpec(text = "目标标题"), timeoutMs = 100L),
                                FlowStep.WaitForConditionStep(
                                    condition = FlowCondition.TargetExists(TargetSpec(text = "详情")),
                                    timeoutMs = 200L,
                                    pollIntervalMs = 50L
                                ),
                                FlowStep.IfBranchStep(
                                    condition = FlowCondition.TargetExists(TargetSpec(text = "确认")),
                                    thenSteps = listOf(
                                        FlowStep.ClickTargetStep(target = TargetSpec(text = "确认"), timeoutMs = 100L),
                                        FlowStep.GlobalActionStep(action = SystemKeyAction.BACK),
                                        FlowStep.BreakLoopStep()
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        val vars = runner.runBlockingForTest(fastFlow)
        assertEquals(2, driver.refreshCount)
        assertEquals(listOf("目标标题", "确认"), driver.clickedTargets)
        assertEquals(listOf(SystemKeyAction.BACK), driver.performedActions)
        assertEquals("2", vars["_loopIndex"])
    }

    @Test
    fun presetTemplatesRoundTripJson() {
        val presets = PresetTemplates.all()
        val encoded = FlowJson.encodeToString(ListSerializer(AutomationFlow.serializer()), presets)
        val decoded = FlowJson.decodeFromString(ListSerializer(AutomationFlow.serializer()), encoded)
        assertEquals(presets.size, decoded.size)
        presets.indices.forEach { i ->
            assertEquals(presets[i].id, decoded[i].id)
            assertEquals(presets[i].name, decoded[i].name)
            assertEquals(StepTreeOps.countSteps(presets[i].steps), StepTreeOps.countSteps(decoded[i].steps))
        }
    }

    @Test
    fun stepTreeOpsSupportsNestedEdits() {
        val ifStep = FlowStep.IfBranchStep(id = "if-1")
        var tree = listOf<FlowStep>(ifStep)

        val child = FlowStep.ToastLogStep(id = "toast-1", message = "ok")
        tree = StepTreeOps.addStep(tree, "if-1", BranchSlot.THEN, child)
        assertEquals(2, StepTreeOps.countSteps(tree))
        assertNotNull(StepTreeOps.findStep(tree, "toast-1"))

        val updated = child.copy(message = "updated")
        tree = StepTreeOps.updateStep(tree, updated)
        assertEquals("updated", (StepTreeOps.findStep(tree, "toast-1") as FlowStep.ToastLogStep).message)

        tree = StepTreeOps.duplicateStep(tree, "toast-1")
        assertEquals(3, StepTreeOps.countSteps(tree))

        val elseChild = FlowStep.BreakLoopStep(id = "brk-1")
        tree = StepTreeOps.addStep(tree, "if-1", BranchSlot.ELSE, elseChild)
        assertEquals(4, StepTreeOps.countSteps(tree))

        tree = StepTreeOps.deleteStep(tree, "brk-1")
        assertNull(StepTreeOps.findStep(tree, "brk-1"))
    }

    @Test
    fun variableLoopAndElseBranchWork() = runTest {
        val driver = FakeAutomationDriver()
        val runner = FlowRunner(driver, this)

        val flow = AutomationFlow(
            name = "var-loop",
            steps = listOf(
                FlowStep.SetVariableStep(varName = "hits", op = VariableOp.SET, value = "0"),
                FlowStep.LoopStep(
                    mode = LoopMode.WHILE_CONDITION,
                    maxIterations = 10,
                    condition = FlowCondition.VariableCompare("hits", CompareOp.LT, "3"),
                    bodySteps = listOf(
                        FlowStep.SetVariableStep(varName = "hits", op = VariableOp.INCREMENT, value = "1")
                    )
                ),
                FlowStep.IfBranchStep(
                    condition = FlowCondition.TargetExists(TargetSpec(type = TargetType.UI_NODE, text = "不存在")),
                    thenSteps = listOf(FlowStep.SetVariableStep(varName = "branch", op = VariableOp.SET, value = "then")),
                    elseSteps = listOf(FlowStep.SetVariableStep(varName = "branch", op = VariableOp.SET, value = "else"))
                )
            )
        )

        val vars = runner.runBlockingForTest(flow)
        assertEquals("3", vars["hits"])
        assertEquals("else", vars["branch"])
        assertTrue(vars.containsKey("_loopIndex"))
    }

    @Test
    fun untilConditionStopsAfterMatch() = runTest {
        val driver = FakeAutomationDriver()
        val runner = FlowRunner(driver, this)

        val flow = AutomationFlow(
            name = "until-loop",
            steps = listOf(
                FlowStep.SetVariableStep(varName = "n", op = VariableOp.SET, value = "0"),
                FlowStep.LoopStep(
                    mode = LoopMode.UNTIL_CONDITION,
                    maxIterations = 10,
                    condition = FlowCondition.VariableCompare("n", CompareOp.GTE, "2"),
                    bodySteps = listOf(
                        FlowStep.SetVariableStep(varName = "n", op = VariableOp.INCREMENT, value = "1")
                    )
                )
            )
        )

        val vars = runner.runBlockingForTest(flow)
        assertEquals("2", vars["n"])
    }

    @Test
    fun youpinKnifeRentalEndToEnd() = runTest {
        val fake = object : AutomationDriver {
            var screen = "page1" // page1 | page2_restock | page2_stock | page3_order | taken_dialog | pay_loading
            var refreshRound = 0
            val clicks = mutableListOf<String>()
            val backs = mutableListOf<SystemKeyAction>()
            val toasts = mutableListOf<String>()

            override fun getScreenSize(): Pair<Int, Int> = 1080 to 2400
            override fun getCurrentPackage(): String = "com.youpin.app"

            override suspend fun findTarget(target: TargetSpec): MatchHit? {
                val texts = when (screen) {
                    "page1" -> listOf("免费领一单", "请输入饰品关键词", "我的资格", "暗影双匕")
                    "page2_restock" -> listOf("该饰品正在补货中")
                    "page2_stock" -> listOf("饰品将不间断补充", "0元租")
                    "page3_order" -> listOf("确认订单", "无保障", "先享后付")
                    "taken_dialog" -> listOf("温馨提示", "该商品已被人下单", "我知道了")
                    "pay_loading" -> listOf("Go to Alipay for payment")
                    else -> emptyList()
                }
                val matched = texts.firstOrNull { NodeMatcher.matchesText(it, target.text, target.matchMode) }
                return matched?.let { MatchHit(540, 1200, 300, 1100, 780, 1300, it) }
            }

            override suspend fun clickTarget(
                target: TargetSpec,
                strategy: ClickStrategy,
                offsetX: Int,
                offsetY: Int,
                jitterPx: Int
            ): MatchHit? {
                assertEquals(ClickStrategy.GESTURE_ONLY, strategy)
                val hit = findTarget(target) ?: return null
                clicks.add(target.text)
                when {
                    screen == "page1" && target.text == "暗影双匕" -> {
                        screen = if (refreshRound == 1) "page2_restock" else "page2_stock"
                    }
                    screen == "page2_stock" && target.text == "0元租" -> {
                        screen = "page3_order"
                    }
                    screen == "page3_order" && target.text == "先享后付" -> {
                        screen = if (refreshRound == 2) "taken_dialog" else "pay_loading"
                    }
                    screen == "taken_dialog" && (target.text == "我知道了" || target.text == "确定") -> {
                        screen = "page3_order"
                    }
                }
                return hit
            }

            override suspend fun tapCoord(xRatio: Float, yRatio: Float, durationMs: Long, jitterPx: Int): Boolean = true

            override suspend fun swipe(
                startXRatio: Float,
                startYRatio: Float,
                endXRatio: Float,
                endYRatio: Float,
                durationMs: Long
            ): Boolean {
                assertEquals("Must always refresh on Page 1", "page1", screen)
                if (endYRatio > startYRatio) refreshRound++
                return true
            }

            override suspend fun inputText(target: TargetSpec, text: String, clearBefore: Boolean): Boolean = true

            override suspend fun performGlobalAction(action: SystemKeyAction): Boolean {
                backs.add(action)
                if (action == SystemKeyAction.BACK) {
                    screen = when (screen) {
                        "page2_restock", "page2_stock" -> "page1"
                        "page3_order" -> "page2_stock"
                        "taken_dialog" -> "page3_order"
                        else -> screen
                    }
                }
                return true
            }

            override suspend fun launchApp(packageName: String): Boolean = true
            override fun showToast(message: String) {
                toasts.add(message)
            }
        }

        val runner = FlowRunner(fake, this)
        val rawPreset = PresetTemplates.youpinKnifeRental()
        assertEquals("preset-youpin-knife-rental-v3", rawPreset.id)

        fun speedUp(step: FlowStep): FlowStep = when (step) {
            is FlowStep.PullToRefreshStep -> step.copy(waitAfterMs = 0L)
            is FlowStep.DelayStep -> step.copy(minMs = 0L, maxMs = 0L)
            is FlowStep.WaitForConditionStep -> step.copy(timeoutMs = 200L, pollIntervalMs = 50L)
            is FlowStep.ClickTargetStep -> step.copy(timeoutMs = 100L)
            is FlowStep.IfBranchStep -> step.copy(
                thenSteps = step.thenSteps.map(::speedUp),
                elseSteps = step.elseSteps.map(::speedUp)
            )
            is FlowStep.LoopStep -> step.copy(bodySteps = step.bodySteps.map(::speedUp))
            else -> step
        }

        val fastPreset = rawPreset.copy(steps = rawPreset.steps.map(::speedUp))
        val vars = runner.runBlockingForTest(fastPreset)

        assertEquals("暗影双匕", vars["刀皮关键词"])
        assertEquals("3", vars["_loopIndex"])
        assertEquals(3, fake.refreshRound)
        assertEquals("pay_loading", fake.screen)
        assertEquals(
            listOf(
                "暗影双匕",
                "暗影双匕", "0元租", "无保障", "先享后付", "我知道了",
                "暗影双匕", "0元租", "无保障", "先享后付"
            ),
            fake.clicks
        )
        // Round 1: page2_restock -> page1 (1 back). Round 2: page3_order -> page2_stock -> page1 (2 backs).
        assertEquals(3, fake.backs.size)
        assertTrue(fake.toasts.any { it.contains("已被人下单") })
        assertTrue(fake.toasts.any { it.contains("抢租成功") })
    }

    @Test
    fun youpinKnifeRentalAutoReturnsToPage1First() = runTest {
        val fake = object : AutomationDriver {
            var screen = "page2_stock" // User accidentally starts on Page 2
            var refreshedOnPage1 = 0
            val clicks = mutableListOf<String>()
            val backs = mutableListOf<SystemKeyAction>()
            val toasts = mutableListOf<String>()

            override fun getScreenSize(): Pair<Int, Int> = 1080 to 2400
            override fun getCurrentPackage(): String = "com.youpin.app"

            override suspend fun findTarget(target: TargetSpec): MatchHit? {
                val texts = when (screen) {
                    "page1" -> listOf("免费领一单", "请输入饰品关键词", "暗影双匕")
                    "page2_stock" -> listOf("饰品将不间断补充", "0元租")
                    "page3_order" -> listOf("确认订单", "无保障", "先享后付")
                    "pay_loading" -> listOf("Go to Alipay for payment")
                    else -> emptyList()
                }
                val matched = texts.firstOrNull { NodeMatcher.matchesText(it, target.text, target.matchMode) }
                return matched?.let { MatchHit(540, 1200, 300, 1100, 780, 1300, it) }
            }

            override suspend fun clickTarget(
                target: TargetSpec,
                strategy: ClickStrategy,
                offsetX: Int,
                offsetY: Int,
                jitterPx: Int
            ): MatchHit? {
                val hit = findTarget(target) ?: return null
                clicks.add(target.text)
                when {
                    screen == "page1" && target.text == "暗影双匕" -> screen = "page2_stock"
                    screen == "page2_stock" && target.text == "0元租" -> screen = "page3_order"
                    screen == "page3_order" && target.text == "先享后付" -> screen = "pay_loading"
                }
                return hit
            }

            override suspend fun tapCoord(xRatio: Float, yRatio: Float, durationMs: Long, jitterPx: Int): Boolean = true

            override suspend fun swipe(
                startXRatio: Float,
                startYRatio: Float,
                endXRatio: Float,
                endYRatio: Float,
                durationMs: Long
            ): Boolean {
                assertEquals("page1", screen)
                refreshedOnPage1++
                return true
            }

            override suspend fun inputText(target: TargetSpec, text: String, clearBefore: Boolean): Boolean = true

            override suspend fun performGlobalAction(action: SystemKeyAction): Boolean {
                backs.add(action)
                if (action == SystemKeyAction.BACK && screen == "page2_stock") {
                    screen = "page1"
                }
                return true
            }

            override suspend fun launchApp(packageName: String): Boolean = true
            override fun showToast(message: String) {
                toasts.add(message)
            }
        }

        fun speedUp(step: FlowStep): FlowStep = when (step) {
            is FlowStep.PullToRefreshStep -> step.copy(waitAfterMs = 0L)
            is FlowStep.DelayStep -> step.copy(minMs = 0L, maxMs = 0L)
            is FlowStep.WaitForConditionStep -> step.copy(timeoutMs = 200L, pollIntervalMs = 50L)
            is FlowStep.ClickTargetStep -> step.copy(timeoutMs = 100L)
            is FlowStep.IfBranchStep -> step.copy(
                thenSteps = step.thenSteps.map(::speedUp),
                elseSteps = step.elseSteps.map(::speedUp)
            )
            is FlowStep.LoopStep -> step.copy(bodySteps = step.bodySteps.map(::speedUp))
            else -> step
        }

        val runner = FlowRunner(fake, this)
        val raw = PresetTemplates.youpinKnifeRental()
        runner.runBlockingForTest(raw.copy(steps = raw.steps.map(::speedUp)))

        assertEquals(1, fake.backs.size)
        assertEquals(1, fake.refreshedOnPage1)
        assertEquals(listOf("暗影双匕", "0元租", "无保障", "先享后付"), fake.clicks)
        assertEquals("pay_loading", fake.screen)
        assertTrue(fake.toasts.any { it.contains("抢租成功") })
    }

    @Test
    fun matchesTextIgnoresOcrSpaces() {
        assertTrue(NodeMatcher.matchesText("0 元租", "0元租", TextMatchMode.CONTAINS))
        assertTrue(NodeMatcher.matchesText("先享 后付", "先享后付", TextMatchMode.EXACT))
    }
}

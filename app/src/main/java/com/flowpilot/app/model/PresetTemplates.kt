package com.flowpilot.app.model

object PresetTemplates {

    fun all(): List<AutomationFlow> = listOf(
        youpinKnifeRental(),
        pullRefreshEnterAndClick(),
        ocrMonitorAndClick(),
        colorImageLoopExample()
    )

    private fun youpinAutoText(text: String): TargetSpec = TargetSpec(
        type = TargetType.AUTO_TEXT,
        text = text,
        matchMode = TextMatchMode.CONTAINS
    )

    private fun youpinIsOnPage1Condition(): FlowCondition = FlowCondition.AnyOf(
        listOf(
            FlowCondition.TargetExists(youpinAutoText("免费领一单")),
            FlowCondition.TargetExists(youpinAutoText("请输入饰品关键词")),
            FlowCondition.TargetExists(youpinAutoText("我的资格"))
        )
    )

    private fun youpinReturnToPage1Steps(): List<FlowStep> = listOf(
        FlowStep.LoopStep(
            name = "返回直到回到第一页（最多4次）",
            mode = LoopMode.UNTIL_CONDITION,
            maxIterations = 4,
            condition = youpinIsOnPage1Condition(),
            bodySteps = listOf(
                FlowStep.GlobalActionStep(
                    name = "按返回键",
                    action = SystemKeyAction.BACK
                ),
                FlowStep.DelayStep(
                    name = "等待页面返回",
                    minMs = 300L,
                    maxMs = 450L
                )
            )
        )
    )

    private fun youpinPaymentSuccessCondition(): FlowCondition = FlowCondition.AnyOf(
        listOf(
            FlowCondition.TargetExists(youpinAutoText("Go to Alipay")),
            FlowCondition.TargetExists(youpinAutoText("Alipay")),
            FlowCondition.TargetExists(youpinAutoText("支付宝")),
            FlowCondition.TargetExists(youpinAutoText("微信支付")),
            FlowCondition.TargetExists(youpinAutoText("确认支付")),
            FlowCondition.TargetExists(youpinAutoText("立即支付")),
            FlowCondition.TargetExists(youpinAutoText("收银台")),
            FlowCondition.InApp("com.eg.android.AlipayGphone")
        )
    )

    private fun youpinDismissTakenDialogAndReturnSteps(): List<FlowStep> = listOf(
        FlowStep.ToastLogStep(
            name = "记录已被抢",
            message = "该商品已被人下单，回到第一页继续刷新",
            showToast = true
        ),
        FlowStep.IfBranchStep(
            name = "关闭温馨提示弹窗",
            condition = FlowCondition.AnyOf(
                listOf(
                    FlowCondition.TargetExists(youpinAutoText("我知道了")),
                    FlowCondition.TargetExists(youpinAutoText("确定"))
                )
            ),
            thenSteps = listOf(
                FlowStep.ClickTargetStep(
                    name = "点击「我知道了」",
                    target = youpinAutoText("我知道了"),
                    timeoutMs = 600L,
                    clickStrategy = ClickStrategy.GESTURE_ONLY,
                    continueOnFail = true
                ),
                FlowStep.ClickTargetStep(
                    name = "点击「确定」",
                    target = youpinAutoText("确定"),
                    timeoutMs = 600L,
                    clickStrategy = ClickStrategy.GESTURE_ONLY,
                    continueOnFail = true
                )
            ),
            elseSteps = listOf(
                FlowStep.GlobalActionStep(
                    name = "返回关闭弹窗",
                    action = SystemKeyAction.BACK
                )
            )
        ),
        FlowStep.DelayStep(
            name = "关闭弹窗缓冲",
            minMs = 200L,
            maxMs = 350L
        )
    ) + youpinReturnToPage1Steps()

    fun youpinKnifeRental(): AutomationFlow = AutomationFlow(
        id = "preset-youpin-knife-rental-v3",
        name = "悠悠有品租刀 v3（第一页刷新抢0元租）",
        description = "固定在第一页（CS2 → 免费租 → 免费领一单 → 匕首）循环下拉刷新。刷出目标刀皮后点进第二页，补货中自动返回第一页；有货依次点「0元租」→「无保障」→「先享后付」；已被下单自动关弹窗并退回第一页继续刷；出现 Go to Alipay / 支付宝支付页自动停止。",
        steps = listOf(
            FlowStep.SetVariableStep(
                name = "第一步：填写你要租的CS刀皮关键词",
                varName = "刀皮关键词",
                op = VariableOp.SET,
                value = "暗影双匕"
            ),
            FlowStep.LoopStep(
                name = "第一页循环刷新抢租（最多999次）",
                mode = LoopMode.FIXED_COUNT,
                maxIterations = 999,
                bodySteps = listOf(
                    FlowStep.IfBranchStep(
                        name = "若不在第一页则先返回第一页",
                        condition = FlowCondition.AllOf(
                            listOf(
                                FlowCondition.TargetNotExists(youpinAutoText("免费领一单")),
                                FlowCondition.TargetNotExists(youpinAutoText("请输入饰品关键词")),
                                FlowCondition.TargetNotExists(youpinAutoText("我的资格"))
                            )
                        ),
                        thenSteps = youpinReturnToPage1Steps()
                    ),
                    FlowStep.PullToRefreshStep(
                        name = "第一页下拉刷新刀皮列表",
                        startYRatio = 0.52f,
                        endYRatio = 0.86f,
                        xRatio = 0.50f,
                        durationMs = 360L,
                        waitAfterMs = 900L
                    ),
                    FlowStep.IfBranchStep(
                        name = "如果第一页出现目标CS刀皮",
                        condition = FlowCondition.TargetExists(youpinAutoText("{{刀皮关键词}}")),
                        thenSteps = listOf(
                            FlowStep.ClickTargetStep(
                                name = "点进目标刀皮（进第二页）",
                                target = youpinAutoText("{{刀皮关键词}}"),
                                timeoutMs = 1500L,
                                clickStrategy = ClickStrategy.GESTURE_ONLY,
                                continueOnFail = true
                            ),
                            FlowStep.WaitForConditionStep(
                                name = "等待第二页加载（补货中 / 0元租）",
                                condition = FlowCondition.AnyOf(
                                    listOf(
                                        FlowCondition.TargetExists(youpinAutoText("正在补货中")),
                                        FlowCondition.TargetExists(youpinAutoText("补货中")),
                                        FlowCondition.TargetExists(youpinAutoText("0元租")),
                                        FlowCondition.TargetExists(youpinAutoText("饰品将不间断补充"))
                                    )
                                ),
                                timeoutMs = 3000L,
                                pollIntervalMs = 200L,
                                failOnTimeout = false
                            ),
                            FlowStep.IfBranchStep(
                                name = "如果显示「该饰品正在补货中」",
                                condition = FlowCondition.AnyOf(
                                    listOf(
                                        FlowCondition.TargetExists(youpinAutoText("正在补货中")),
                                        FlowCondition.TargetExists(youpinAutoText("补货中"))
                                    )
                                ),
                                thenSteps = listOf(
                                    FlowStep.ToastLogStep(
                                        name = "记录补货中",
                                        message = "该饰品正在补货中，返回第一页接着刷新",
                                        showToast = false
                                    )
                                ) + youpinReturnToPage1Steps(),
                                elseSteps = listOf(
                                    FlowStep.IfBranchStep(
                                        name = "如果第二页有货（出现「0元租」）",
                                        condition = FlowCondition.TargetExists(youpinAutoText("0元租")),
                                        thenSteps = listOf(
                                            FlowStep.ClickTargetStep(
                                                name = "点击「0元租」（进确认订单页）",
                                                target = youpinAutoText("0元租"),
                                                timeoutMs = 2000L,
                                                clickStrategy = ClickStrategy.GESTURE_ONLY,
                                                continueOnFail = true
                                            ),
                                            FlowStep.WaitForConditionStep(
                                                name = "等待确认订单页加载（无保障 / 已被人下单）",
                                                condition = FlowCondition.AnyOf(
                                                    listOf(
                                                        FlowCondition.TargetExists(youpinAutoText("无保障")),
                                                        FlowCondition.TargetExists(youpinAutoText("确认订单")),
                                                        FlowCondition.TargetExists(youpinAutoText("已被人下单")),
                                                        FlowCondition.TargetExists(youpinAutoText("温馨提示"))
                                                    )
                                                ),
                                                timeoutMs = 3000L,
                                                pollIntervalMs = 200L,
                                                failOnTimeout = false
                                            ),
                                            FlowStep.IfBranchStep(
                                                name = "如果直接提示「该商品已被人下单」",
                                                condition = FlowCondition.AnyOf(
                                                    listOf(
                                                        FlowCondition.TargetExists(youpinAutoText("已被人下单")),
                                                        FlowCondition.TargetExists(youpinAutoText("温馨提示"))
                                                    )
                                                ),
                                                thenSteps = youpinDismissTakenDialogAndReturnSteps(),
                                                elseSteps = listOf(
                                                    FlowStep.ClickTargetStep(
                                                        name = "点击「无保障」",
                                                        target = youpinAutoText("无保障"),
                                                        timeoutMs = 2000L,
                                                        clickStrategy = ClickStrategy.GESTURE_ONLY,
                                                        continueOnFail = true
                                                    ),
                                                    FlowStep.DelayStep(
                                                        name = "等待选中无保障生效",
                                                        minMs = 220L,
                                                        maxMs = 340L
                                                    ),
                                                    FlowStep.ClickTargetStep(
                                                        name = "点击「先享后付」",
                                                        target = youpinAutoText("先享后付"),
                                                        timeoutMs = 2000L,
                                                        clickStrategy = ClickStrategy.GESTURE_ONLY,
                                                        continueOnFail = true
                                                    ),
                                                    FlowStep.WaitForConditionStep(
                                                        name = "等待下单结果（已被人下单 或 跳转支付宝）",
                                                        condition = FlowCondition.AnyOf(
                                                            listOf(
                                                                FlowCondition.TargetExists(youpinAutoText("已被人下单")),
                                                                FlowCondition.TargetExists(youpinAutoText("温馨提示")),
                                                                youpinPaymentSuccessCondition()
                                                            )
                                                        ),
                                                        timeoutMs = 4500L,
                                                        pollIntervalMs = 200L,
                                                        failOnTimeout = false
                                                    ),
                                                    FlowStep.IfBranchStep(
                                                        name = "如果弹出「温馨提示：该商品已被人下单」",
                                                        condition = FlowCondition.AnyOf(
                                                            listOf(
                                                                FlowCondition.TargetExists(youpinAutoText("已被人下单")),
                                                                FlowCondition.TargetExists(youpinAutoText("温馨提示"))
                                                            )
                                                        ),
                                                        thenSteps = youpinDismissTakenDialogAndReturnSteps(),
                                                        elseSteps = listOf(
                                                            FlowStep.IfBranchStep(
                                                                name = "如果成功跳转支付宝支付",
                                                                condition = youpinPaymentSuccessCondition(),
                                                                thenSteps = listOf(
                                                                    FlowStep.ToastLogStep(
                                                                        name = "抢租成功提示",
                                                                        message = "已成功跳转支付宝支付！抢租成功，请尽快完成支付",
                                                                        showToast = true
                                                                    ),
                                                                    FlowStep.StopFlowStep(name = "成功跳转支付，停止流程")
                                                                ),
                                                                elseSteps = listOf(
                                                                    FlowStep.ToastLogStep(
                                                                        name = "未检测到支付跳转",
                                                                        message = "未检测到支付跳转，返回第一页继续刷新",
                                                                        showToast = false
                                                                    )
                                                                ) + youpinReturnToPage1Steps()
                                                            )
                                                        )
                                                    )
                                                )
                                            )
                                        ),
                                        elseSteps = listOf(
                                            FlowStep.ToastLogStep(
                                                name = "当前页暂无0元租",
                                                message = "当前页暂无可租「0元租」，返回第一页继续刷新",
                                                showToast = false
                                            )
                                        ) + youpinReturnToPage1Steps()
                                    )
                                )
                            )
                        ),
                        elseSteps = listOf(
                            FlowStep.DelayStep(
                                name = "未刷出目标刀皮，等待下轮刷新",
                                minMs = 350L,
                                maxMs = 650L
                            )
                        )
                    )
                )
            )
        )
    )

    fun pullRefreshEnterAndClick(): AutomationFlow = AutomationFlow(
        id = "preset-pull-refresh-enter",
        name = "下拉刷新 → 检测出现 → 点击进入 → 二次操作",
        description = "循环下拉刷新列表，出现目标控件后点击进入详情页；等待详情页特征出现后再判断并点击确认按钮，完成后提示并退出循环。",
        steps = listOf(
            FlowStep.LoopStep(
                name = "循环刷新监测（最多30次）",
                mode = LoopMode.FIXED_COUNT,
                maxIterations = 30,
                bodySteps = listOf(
                    FlowStep.PullToRefreshStep(
                        name = "下拉刷新列表",
                        startYRatio = 0.25f,
                        endYRatio = 0.72f,
                        xRatio = 0.50f,
                        durationMs = 450L,
                        waitAfterMs = 1500L
                    ),
                    FlowStep.IfBranchStep(
                        name = "如果出现目标条目",
                        condition = FlowCondition.TargetExists(
                            TargetSpec(
                                type = TargetType.UI_NODE,
                                text = "目标标题",
                                matchMode = TextMatchMode.CONTAINS
                            )
                        ),
                        thenSteps = listOf(
                            FlowStep.ToastLogStep(
                                name = "记录发现目标",
                                message = "检测到目标条目，准备点击进入",
                                showToast = true
                            ),
                            FlowStep.ClickTargetStep(
                                name = "点击进入目标页",
                                target = TargetSpec(
                                    type = TargetType.UI_NODE,
                                    text = "目标标题",
                                    matchMode = TextMatchMode.CONTAINS
                                ),
                                timeoutMs = 2500L,
                                continueOnFail = true
                            ),
                            FlowStep.WaitForConditionStep(
                                name = "等待进入详情页",
                                condition = FlowCondition.TargetExists(
                                    TargetSpec(
                                        type = TargetType.UI_NODE,
                                        text = "详情",
                                        matchMode = TextMatchMode.CONTAINS
                                    )
                                ),
                                timeoutMs = 4000L,
                                pollIntervalMs = 350L,
                                failOnTimeout = false
                            ),
                            FlowStep.IfBranchStep(
                                name = "如果详情页出现「确认」按钮",
                                condition = FlowCondition.TargetExists(
                                    TargetSpec(
                                        type = TargetType.UI_NODE,
                                        text = "确认",
                                        matchMode = TextMatchMode.CONTAINS
                                    )
                                ),
                                thenSteps = listOf(
                                    FlowStep.ClickTargetStep(
                                        name = "点击确认按钮",
                                        target = TargetSpec(
                                            type = TargetType.UI_NODE,
                                            text = "确认",
                                            matchMode = TextMatchMode.CONTAINS
                                        ),
                                        timeoutMs = 2500L
                                    ),
                                    FlowStep.ToastLogStep(
                                        name = "完成提示",
                                        message = "已完成二次点击操作！",
                                        showToast = true
                                    ),
                                    FlowStep.DelayStep(
                                        name = "停留确认结果",
                                        minMs = 600L,
                                        maxMs = 900L
                                    ),
                                    FlowStep.GlobalActionStep(
                                        name = "返回上一页",
                                        action = SystemKeyAction.BACK
                                    ),
                                    FlowStep.BreakLoopStep(name = "任务完成跳出循环")
                                ),
                                elseSteps = listOf(
                                    FlowStep.ToastLogStep(
                                        name = "未出现确认按钮",
                                        message = "已进入页面，但未发现「确认」，返回继续刷新",
                                        showToast = false
                                    ),
                                    FlowStep.GlobalActionStep(
                                        name = "返回列表页",
                                        action = SystemKeyAction.BACK
                                    )
                                )
                            )
                        ),
                        elseSteps = listOf(
                            FlowStep.ToastLogStep(
                                name = "本轮未发现",
                                message = "未检测到目标条目，等待后继续下一轮下拉刷新",
                                showToast = false
                            ),
                            FlowStep.DelayStep(
                                name = "刷新间隔等待",
                                minMs = 1000L,
                                maxMs = 1600L
                            )
                        )
                    )
                )
            )
        )
    )

    fun ocrMonitorAndClick(): AutomationFlow = AutomationFlow(
        id = "preset-ocr-monitor",
        name = "屏幕 OCR 文字监测与自动点击",
        description = "适用于游戏、WebView 或无法读取无障碍控件的界面。通过离线中文 OCR 检测文字并自动点击。",
        steps = listOf(
            FlowStep.LoopStep(
                name = "OCR 循环扫描（最多20次）",
                mode = LoopMode.FIXED_COUNT,
                maxIterations = 20,
                bodySteps = listOf(
                    FlowStep.IfBranchStep(
                        name = "如果屏幕上识别到「领取」",
                        condition = FlowCondition.TargetExists(
                            TargetSpec(
                                type = TargetType.OCR_TEXT,
                                text = "领取",
                                matchMode = TextMatchMode.CONTAINS
                            )
                        ),
                        thenSteps = listOf(
                            FlowStep.ClickTargetStep(
                                name = "OCR 点击「领取」",
                                target = TargetSpec(
                                    type = TargetType.OCR_TEXT,
                                    text = "领取",
                                    matchMode = TextMatchMode.CONTAINS
                                ),
                                timeoutMs = 2000L,
                                clickStrategy = ClickStrategy.GESTURE_ONLY
                            ),
                            FlowStep.DelayStep(
                                name = "等待弹窗或动画",
                                minMs = 800L,
                                maxMs = 1200L
                            ),
                            FlowStep.IfBranchStep(
                                name = "如果弹出「确定」",
                                condition = FlowCondition.TargetExists(
                                    TargetSpec(
                                        type = TargetType.OCR_TEXT,
                                        text = "确定",
                                        matchMode = TextMatchMode.CONTAINS
                                    )
                                ),
                                thenSteps = listOf(
                                    FlowStep.ClickTargetStep(
                                        name = "点击弹窗「确定」",
                                        target = TargetSpec(
                                            type = TargetType.OCR_TEXT,
                                            text = "确定",
                                            matchMode = TextMatchMode.CONTAINS
                                        ),
                                        clickStrategy = ClickStrategy.GESTURE_ONLY
                                    )
                                )
                            )
                        ),
                        elseSteps = listOf(
                            FlowStep.DelayStep(
                                name = "未找到文字，等待重试",
                                minMs = 1200L,
                                maxMs = 1800L
                            )
                        )
                    )
                )
            )
        )
    )

    fun colorImageLoopExample(): AutomationFlow = AutomationFlow(
        id = "preset-color-image-loop",
        name = "找色 / 找图循环计数示例",
        description = "结合变量计数器、屏幕找色与找图模板匹配，适合固定图标与高亮状态检测。",
        steps = listOf(
            FlowStep.SetVariableStep(
                name = "初始化命中计数",
                varName = "hits",
                op = VariableOp.SET,
                value = "0"
            ),
            FlowStep.LoopStep(
                name = "当命中次数 < 5 时循环",
                mode = LoopMode.WHILE_CONDITION,
                maxIterations = 50,
                condition = FlowCondition.VariableCompare(
                    varName = "hits",
                    op = CompareOp.LT,
                    expected = "5"
                ),
                bodySteps = listOf(
                    FlowStep.IfBranchStep(
                        name = "如果检测到指定高亮色",
                        condition = FlowCondition.TargetExists(
                            TargetSpec(
                                type = TargetType.COLOR,
                                colorHex = "#FF5722",
                                colorTolerance = 22,
                                minMatchPixels = 8,
                                roi = NormalizedRect(0.1f, 0.2f, 0.9f, 0.9f)
                            )
                        ),
                        thenSteps = listOf(
                            FlowStep.ClickTargetStep(
                                name = "点击目标色区域",
                                target = TargetSpec(
                                    type = TargetType.COLOR,
                                    colorHex = "#FF5722",
                                    colorTolerance = 22,
                                    minMatchPixels = 8,
                                    roi = NormalizedRect(0.1f, 0.2f, 0.9f, 0.9f)
                                ),
                                clickStrategy = ClickStrategy.GESTURE_ONLY
                            ),
                            FlowStep.SetVariableStep(
                                name = "命中次数 +1",
                                varName = "hits",
                                op = VariableOp.INCREMENT,
                                value = "1"
                            ),
                            FlowStep.ToastLogStep(
                                name = "输出进度",
                                message = "已点击高亮目标，累计 {{hits}} 次",
                                showToast = true
                            )
                        ),
                        elseSteps = listOf(
                            FlowStep.IfBranchStep(
                                name = "否则尝试找图模板",
                                condition = FlowCondition.TargetExists(
                                    TargetSpec(
                                        type = TargetType.IMAGE_TEMPLATE,
                                        templateName = "请先截取模板",
                                        imageThreshold = 0.85f
                                    )
                                ),
                                thenSteps = listOf(
                                    FlowStep.ClickTargetStep(
                                        name = "点击匹配模板",
                                        target = TargetSpec(
                                            type = TargetType.IMAGE_TEMPLATE,
                                            templateName = "请先截取模板",
                                            imageThreshold = 0.85f
                                        ),
                                        clickStrategy = ClickStrategy.GESTURE_ONLY
                                    ),
                                    FlowStep.SetVariableStep(
                                        name = "命中次数 +1",
                                        varName = "hits",
                                        op = VariableOp.INCREMENT,
                                        value = "1"
                                    )
                                ),
                                elseSteps = listOf(
                                    FlowStep.DelayStep(
                                        name = "等待下一帧检测",
                                        minMs = 900L,
                                        maxMs = 1300L
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
    )
}

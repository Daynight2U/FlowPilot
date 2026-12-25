package com.flowpilot.app.engine

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.flowpilot.app.model.ClickStrategy
import com.flowpilot.app.model.MatchHit
import com.flowpilot.app.model.TargetSpec
import com.flowpilot.app.model.TextMatchMode
import com.flowpilot.app.model.UiNodeSnapshot
import com.flowpilot.app.service.FlowAccessibilityService
import kotlin.random.Random

object NodeMatcher {

    fun matchesText(candidate: String, pattern: String, mode: TextMatchMode): Boolean {
        if (pattern.isEmpty()) return true
        if (candidate.isEmpty()) return false
        val normalizedCandidate = candidate.replace(Regex("\\s+"), "")
        val normalizedPattern = pattern.replace(Regex("\\s+"), "")
        return when (mode) {
            TextMatchMode.CONTAINS ->
                candidate.contains(pattern, ignoreCase = true) ||
                    (normalizedPattern.isNotEmpty() && normalizedCandidate.contains(normalizedPattern, ignoreCase = true))
            TextMatchMode.EXACT ->
                candidate.equals(pattern, ignoreCase = true) ||
                    normalizedCandidate.equals(normalizedPattern, ignoreCase = true)
            TextMatchMode.REGEX -> runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(candidate) }
                .getOrDefault(false)
        }
    }

    private data class CandidateNode(
        val node: AccessibilityNodeInfo,
        val isVisible: Boolean,
        val top: Int,
        val left: Int
    )

    private fun collectRoots(service: AccessibilityService, selfPackageName: String): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val seenWindowIds = mutableSetOf<Int>()

        val active = runCatching { service.rootInActiveWindow }.getOrNull()
        if (active != null && active.packageName?.toString().orEmpty() != selfPackageName) {
            roots.add(active)
            seenWindowIds.add(active.windowId)
        }

        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        for (window in windows) {
            if (window.id in seenWindowIds) continue
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = runCatching { window.root }.getOrNull() ?: continue
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg == selfPackageName) continue
            roots.add(root)
            seenWindowIds.add(window.id)
        }
        return roots
    }

    private fun nodeMatchesTarget(
        node: AccessibilityNodeInfo,
        target: TargetSpec,
        screenW: Int,
        screenH: Int,
        rect: Rect
    ): Boolean {
        if (target.text.isBlank() && target.viewId.isBlank() && target.className.isBlank()) {
            return false
        }
        val pkg = node.packageName?.toString().orEmpty()
        if (target.packageName.isNotBlank() && !pkg.contains(target.packageName, ignoreCase = true)) {
            return false
        }
        val viewId = node.viewIdResourceName.orEmpty()
        if (target.viewId.isNotBlank() && !viewId.contains(target.viewId, ignoreCase = true)) {
            return false
        }
        val cls = node.className?.toString().orEmpty()
        if (target.className.isNotBlank() && !cls.contains(target.className, ignoreCase = true)) {
            return false
        }
        if (target.clickableOnly && !node.isClickable) {
            return false
        }
        if (target.text.isNotBlank()) {
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val textOk = matchesText(text, target.text, target.matchMode) ||
                matchesText(desc, target.text, target.matchMode)
            if (!textOk) return false
        }
        node.getBoundsInScreen(rect)
        val intersectsScreen = rect.width() > 0 && rect.height() > 0 &&
            rect.right > 0 && rect.bottom > 0 &&
            rect.left < screenW && rect.top < screenH
        if (!intersectsScreen) return false
        if (target.roi != null) {
            val cxRatio = rect.centerX().toFloat() / screenW
            val cyRatio = rect.centerY().toFloat() / screenH
            if (cxRatio !in target.roi.left..target.roi.right || cyRatio !in target.roi.top..target.roi.bottom) {
                return false
            }
        }
        return true
    }

    private fun sortCandidates(candidates: List<CandidateNode>): List<AccessibilityNodeInfo> =
        candidates
            .sortedWith(
                compareByDescending<CandidateNode> { it.isVisible }
                    .thenBy { it.top }
                    .thenBy { it.left }
            )
            .map { it.node }

    private fun findMatchingNodes(
        service: AccessibilityService,
        target: TargetSpec,
        selfPackageName: String
    ): List<AccessibilityNodeInfo> {
        val display = service.resources.displayMetrics
        val screenW = display.widthPixels.coerceAtLeast(1)
        val screenH = display.heightPixels.coerceAtLeast(1)
        val roots = collectRoots(service, selfPackageName)
        if (roots.isEmpty()) return emptyList()

        val rect = Rect()

        // Fast Path A: native ViewId lookup (single Binder IPC)
        if (target.viewId.isNotBlank()) {
            val fast = mutableListOf<CandidateNode>()
            for (root in roots) {
                val found = runCatching { root.findAccessibilityNodeInfosByViewId(target.viewId) }
                    .getOrNull().orEmpty()
                for (node in found) {
                    if (nodeMatchesTarget(node, target, screenW, screenH, rect)) {
                        fast.add(CandidateNode(node, node.isVisibleToUser, rect.top, rect.left))
                    }
                }
            }
            if (fast.isNotEmpty()) {
                return sortCandidates(fast)
            }
        }

        // Fast Path B: native Text lookup (single Binder IPC)
        if (target.text.isNotBlank() && target.matchMode != TextMatchMode.REGEX) {
            val fast = mutableListOf<CandidateNode>()
            for (root in roots) {
                val found = runCatching { root.findAccessibilityNodeInfosByText(target.text) }
                    .getOrNull().orEmpty()
                for (node in found) {
                    if (nodeMatchesTarget(node, target, screenW, screenH, rect)) {
                        fast.add(CandidateNode(node, node.isVisibleToUser, rect.top, rect.left))
                    }
                }
            }
            if (fast.isNotEmpty()) {
                return sortCandidates(fast)
            }
        }

        // Bounded Fallback DFS (prevents multi-second stalls on huge WebView/RecyclerView trees)
        val results = mutableListOf<CandidateNode>()
        val deadlineMs = System.currentTimeMillis() + 350L
        val maxVisited = 450
        val maxDepth = 28
        var visited = 0

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || visited >= maxVisited || depth > maxDepth || System.currentTimeMillis() > deadlineMs) {
                return
            }
            visited++

            if (nodeMatchesTarget(node, target, screenW, screenH, rect)) {
                results.add(CandidateNode(node, node.isVisibleToUser, rect.top, rect.left))
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (visited >= maxVisited || System.currentTimeMillis() > deadlineMs) return
                traverse(node.getChild(i), depth + 1)
            }
        }

        for (root in roots) {
            if (visited >= maxVisited || System.currentTimeMillis() > deadlineMs) break
            traverse(root, 0)
        }
        return sortCandidates(results)
    }

    fun findNode(
        service: AccessibilityService,
        target: TargetSpec,
        selfPackageName: String
    ): MatchHit? {
        val nodes = findMatchingNodes(service, target, selfPackageName)
        if (nodes.isEmpty()) return null
        val picked = nodes[target.index.coerceIn(0, nodes.lastIndex)]
        val rect = Rect()
        picked.getBoundsInScreen(rect)
        val matchedLabel = picked.text?.toString().orEmpty()
            .ifBlank { picked.contentDescription?.toString().orEmpty() }
            .ifBlank { picked.viewIdResourceName.orEmpty() }
        return MatchHit(
            x = rect.centerX(),
            y = rect.centerY(),
            left = rect.left,
            top = rect.top,
            right = rect.right,
            bottom = rect.bottom,
            matchedText = matchedLabel,
            confidence = 1f
        )
    }

    suspend fun clickNodeOrCenter(
        service: FlowAccessibilityService,
        target: TargetSpec,
        selfPackageName: String,
        strategy: ClickStrategy,
        offsetX: Int,
        offsetY: Int,
        jitterPx: Int
    ): MatchHit? {
        val nodes = findMatchingNodes(service, target, selfPackageName)
        if (nodes.isEmpty()) return null
        val picked = nodes[target.index.coerceIn(0, nodes.lastIndex)]
        val rect = Rect()
        picked.getBoundsInScreen(rect)
        val matchedLabel = picked.text?.toString().orEmpty()
            .ifBlank { picked.contentDescription?.toString().orEmpty() }
            .ifBlank { picked.viewIdResourceName.orEmpty() }

        val jx = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val jy = if (jitterPx > 0) Random.nextInt(-jitterPx, jitterPx + 1) else 0
        val clickX = (rect.centerX() + offsetX + jx).coerceAtLeast(1)
        val clickY = (rect.centerY() + offsetY + jy).coerceAtLeast(1)

        var clicked = false
        if (strategy == ClickStrategy.AUTO && offsetX == 0 && offsetY == 0) {
            if (picked.isClickable) {
                clicked = picked.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                val parent = picked.parent
                if (parent != null && parent.isClickable) {
                    val parentRect = Rect()
                    parent.getBoundsInScreen(parentRect)
                    if (parentRect.width() <= rect.width() + 80 && parentRect.height() <= rect.height() + 80) {
                        clicked = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                }
            }
        }
        if (!clicked) {
            clicked = service.dispatchTap(clickX.toFloat(), clickY.toFloat(), 80L)
        }
        if (!clicked) return null

        return MatchHit(
            x = clickX,
            y = clickY,
            left = rect.left,
            top = rect.top,
            right = rect.right,
            bottom = rect.bottom,
            matchedText = matchedLabel,
            confidence = 1f
        )
    }

    fun inputTextToNode(
        service: AccessibilityService,
        target: TargetSpec,
        text: String,
        clearBefore: Boolean,
        selfPackageName: String
    ): Boolean {
        val nodes = findMatchingNodes(service, target, selfPackageName)
        val candidate = nodes.firstOrNull { it.isEditable }
            ?: nodes.firstOrNull()
            ?: run {
                val roots = collectRoots(service, selfPackageName)
                roots.firstNotNullOfOrNull { it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }
            }
            ?: return false

        candidate.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (clearBefore) {
            val clearArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
            }
            candidate.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return candidate.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun snapshotInteractiveNodes(
        service: AccessibilityService,
        selfPackageName: String,
        maxCount: Int = 80
    ): List<UiNodeSnapshot> {
        val list = mutableListOf<UiNodeSnapshot>()
        val seen = mutableSetOf<String>()
        val rect = Rect()
        val deadlineMs = System.currentTimeMillis() + 500L
        val maxVisited = 600
        val maxDepth = 28
        var visited = 0

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (
                node == null ||
                list.size >= maxCount ||
                visited >= maxVisited ||
                depth > maxDepth ||
                System.currentTimeMillis() > deadlineMs
            ) {
                return
            }
            visited++

            val text = node.text?.toString().orEmpty().trim()
            val desc = node.contentDescription?.toString().orEmpty().trim()
            val viewId = node.viewIdResourceName.orEmpty().trim()
            val cls = node.className?.toString().orEmpty()
            val pkg = node.packageName?.toString().orEmpty()

            node.getBoundsInScreen(rect)
            val interesting = (text.isNotEmpty() || desc.isNotEmpty() || (node.isClickable && viewId.isNotEmpty()) || node.isEditable)
            if (interesting && rect.width() > 6 && rect.height() > 6) {
                val key = "$text|$desc|$viewId|${rect.left},${rect.top},${rect.right},${rect.bottom}"
                if (seen.add(key)) {
                    list.add(
                        UiNodeSnapshot(
                            text = text,
                            contentDescription = desc,
                            viewId = viewId,
                            className = cls,
                            packageName = pkg,
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom,
                            isClickable = node.isClickable,
                            isEditable = node.isEditable
                        )
                    )
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (list.size >= maxCount || visited >= maxVisited || System.currentTimeMillis() > deadlineMs) return
                traverse(node.getChild(i), depth + 1)
            }
        }

        for (root in collectRoots(service, selfPackageName)) {
            if (list.size >= maxCount || visited >= maxVisited || System.currentTimeMillis() > deadlineMs) break
            traverse(root, 0)
        }
        return list.sortedBy { it.top * 10000 + it.left }
    }
}

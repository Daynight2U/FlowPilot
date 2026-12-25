package com.flowpilot.app.model

enum class BranchSlot {
    ROOT,
    THEN,
    ELSE,
    LOOP_BODY
}

object StepTreeOps {

    fun addStep(
        root: List<FlowStep>,
        parentId: String?,
        slot: BranchSlot,
        newStep: FlowStep
    ): List<FlowStep> {
        if (parentId == null || slot == BranchSlot.ROOT) {
            return root + newStep
        }
        return root.map { step ->
            when {
                step.id == parentId && step is FlowStep.IfBranchStep && slot == BranchSlot.THEN ->
                    step.copy(thenSteps = step.thenSteps + newStep)

                step.id == parentId && step is FlowStep.IfBranchStep && slot == BranchSlot.ELSE ->
                    step.copy(elseSteps = step.elseSteps + newStep)

                step.id == parentId && step is FlowStep.LoopStep && slot == BranchSlot.LOOP_BODY ->
                    step.copy(bodySteps = step.bodySteps + newStep)

                step is FlowStep.IfBranchStep -> step.copy(
                    thenSteps = addStep(step.thenSteps, parentId, slot, newStep),
                    elseSteps = addStep(step.elseSteps, parentId, slot, newStep)
                )

                step is FlowStep.LoopStep -> step.copy(
                    bodySteps = addStep(step.bodySteps, parentId, slot, newStep)
                )

                else -> step
            }
        }
    }

    fun updateStep(root: List<FlowStep>, updated: FlowStep): List<FlowStep> =
        root.map { step ->
            when {
                step.id == updated.id -> updated
                step is FlowStep.IfBranchStep -> step.copy(
                    thenSteps = updateStep(step.thenSteps, updated),
                    elseSteps = updateStep(step.elseSteps, updated)
                )
                step is FlowStep.LoopStep -> step.copy(
                    bodySteps = updateStep(step.bodySteps, updated)
                )
                else -> step
            }
        }

    fun deleteStep(root: List<FlowStep>, stepId: String): List<FlowStep> =
        root.filterNot { it.id == stepId }.map { step ->
            when (step) {
                is FlowStep.IfBranchStep -> step.copy(
                    thenSteps = deleteStep(step.thenSteps, stepId),
                    elseSteps = deleteStep(step.elseSteps, stepId)
                )
                is FlowStep.LoopStep -> step.copy(
                    bodySteps = deleteStep(step.bodySteps, stepId)
                )
                else -> step
            }
        }

    fun moveStep(root: List<FlowStep>, stepId: String, delta: Int): List<FlowStep> {
        val index = root.indexOfFirst { it.id == stepId }
        if (index >= 0) {
            val target = (index + delta).coerceIn(0, root.lastIndex)
            if (target == index) return root
            val mutable = root.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            return mutable
        }
        return root.map { step ->
            when (step) {
                is FlowStep.IfBranchStep -> step.copy(
                    thenSteps = moveStep(step.thenSteps, stepId, delta),
                    elseSteps = moveStep(step.elseSteps, stepId, delta)
                )
                is FlowStep.LoopStep -> step.copy(
                    bodySteps = moveStep(step.bodySteps, stepId, delta)
                )
                else -> step
            }
        }
    }

    fun duplicateStep(root: List<FlowStep>, stepId: String): List<FlowStep> {
        val index = root.indexOfFirst { it.id == stepId }
        if (index >= 0) {
            val mutable = root.toMutableList()
            val copy = mutable[index].cloneWithNewIds()
            mutable.add(index + 1, copy)
            return mutable
        }
        return root.map { step ->
            when (step) {
                is FlowStep.IfBranchStep -> step.copy(
                    thenSteps = duplicateStep(step.thenSteps, stepId),
                    elseSteps = duplicateStep(step.elseSteps, stepId)
                )
                is FlowStep.LoopStep -> step.copy(
                    bodySteps = duplicateStep(step.bodySteps, stepId)
                )
                else -> step
            }
        }
    }

    fun findStep(root: List<FlowStep>, stepId: String): FlowStep? {
        for (step in root) {
            if (step.id == stepId) return step
            val nested = when (step) {
                is FlowStep.IfBranchStep ->
                    findStep(step.thenSteps, stepId) ?: findStep(step.elseSteps, stepId)
                is FlowStep.LoopStep -> findStep(step.bodySteps, stepId)
                else -> null
            }
            if (nested != null) return nested
        }
        return null
    }

    fun countSteps(root: List<FlowStep>): Int = root.sumOf { step ->
        1 + when (step) {
            is FlowStep.IfBranchStep -> countSteps(step.thenSteps) + countSteps(step.elseSteps)
            is FlowStep.LoopStep -> countSteps(step.bodySteps)
            else -> 0
        }
    }
}

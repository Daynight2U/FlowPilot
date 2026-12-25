package com.flowpilot.app.data

import android.content.Context
import com.flowpilot.app.model.AutomationFlow
import com.flowpilot.app.model.FlowJson
import com.flowpilot.app.model.PickedSample
import com.flowpilot.app.model.PresetTemplates
import com.flowpilot.app.model.cloneWithNewIds
import com.flowpilot.app.model.newId
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

class FlowRepository(context: Context) {
    private val storageFile = File(context.filesDir, "flows.json")

    private val _flows = MutableStateFlow<List<AutomationFlow>>(emptyList())
    val flows: StateFlow<List<AutomationFlow>> = _flows.asStateFlow()

    private val _activeFlowId = MutableStateFlow<String?>(null)
    val activeFlowId: StateFlow<String?> = _activeFlowId.asStateFlow()

    private val _lastPickedSample = MutableStateFlow<PickedSample?>(null)
    val lastPickedSample: StateFlow<PickedSample?> = _lastPickedSample.asStateFlow()

    init {
        loadOrSeed()
    }

    private fun loadOrSeed() {
        val loaded = runCatching {
            if (storageFile.exists()) {
                val raw = storageFile.readText(Charsets.UTF_8)
                FlowJson.decodeFromString(ListSerializer(AutomationFlow.serializer()), raw)
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        val latestYoupinPreset = PresetTemplates.youpinKnifeRental()
        val initial = if (loaded.isEmpty()) {
            PresetTemplates.all().also { saveInternal(it) }
        } else if (loaded.none { it.id == latestYoupinPreset.id }) {
            (listOf(latestYoupinPreset) + loaded).also { saveInternal(it) }
        } else {
            loaded
        }
        _flows.value = initial
        _activeFlowId.value = initial.firstOrNull { it.id == latestYoupinPreset.id }?.id ?: initial.firstOrNull()?.id
    }

    private fun saveInternal(list: List<AutomationFlow>) {
        runCatching {
            val encoded = FlowJson.encodeToString(ListSerializer(AutomationFlow.serializer()), list)
            storageFile.writeText(encoded, Charsets.UTF_8)
        }
    }

    fun getFlowById(id: String?): AutomationFlow? =
        if (id == null) null else _flows.value.firstOrNull { it.id == id }

    fun setActiveFlow(flowId: String) {
        if (_flows.value.any { it.id == flowId }) {
            _activeFlowId.value = flowId
        }
    }

    fun setLastPickedSample(sample: PickedSample?) {
        _lastPickedSample.value = sample
    }

    fun createBlankFlow(name: String = "新建自动化流程"): AutomationFlow {
        val flow = AutomationFlow(
            id = newId(),
            name = name,
            description = "点击「+ 添加步骤」编排你的动作与条件判断",
            steps = emptyList()
        )
        upsertFlow(flow)
        _activeFlowId.value = flow.id
        return flow
    }

    fun upsertFlow(flow: AutomationFlow) {
        val stamped = flow.copy(updatedAt = System.currentTimeMillis())
        val current = _flows.value.toMutableList()
        val idx = current.indexOfFirst { it.id == stamped.id }
        if (idx >= 0) {
            current[idx] = stamped
        } else {
            current.add(0, stamped)
        }
        _flows.value = current
        if (_activeFlowId.value == null) {
            _activeFlowId.value = stamped.id
        }
        saveInternal(current)
    }

    fun duplicateFlow(flowId: String): AutomationFlow? {
        val origin = getFlowById(flowId) ?: return null
        val cloned = origin.copy(
            id = newId(),
            name = "${origin.name} (副本)",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            steps = origin.steps.map { it.cloneWithNewIds() }
        )
        upsertFlow(cloned)
        return cloned
    }

    fun deleteFlow(flowId: String) {
        val next = _flows.value.filterNot { it.id == flowId }
        _flows.value = next
        if (_activeFlowId.value == flowId) {
            _activeFlowId.value = next.firstOrNull()?.id
        }
        saveInternal(next)
    }

    fun importPreset(template: AutomationFlow): AutomationFlow {
        val cloned = template.copy(
            id = newId(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            steps = template.steps.map { it.cloneWithNewIds() }
        )
        upsertFlow(cloned)
        _activeFlowId.value = cloned.id
        return cloned
    }

    fun exportFlowJson(flow: AutomationFlow): String =
        FlowJson.encodeToString(AutomationFlow.serializer(), flow)

    fun exportAllJson(): String =
        FlowJson.encodeToString(ListSerializer(AutomationFlow.serializer()), _flows.value)

    fun importFromJson(raw: String): Result<List<AutomationFlow>> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "JSON 内容为空" }
        val imported = if (trimmed.startsWith("[")) {
            FlowJson.decodeFromString(ListSerializer(AutomationFlow.serializer()), trimmed)
        } else {
            listOf(FlowJson.decodeFromString(AutomationFlow.serializer(), trimmed))
        }
        require(imported.isNotEmpty()) { "未解析到任何流程" }

        val remapped = imported.map { flow ->
            flow.copy(
                id = newId(),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                steps = flow.steps.map { it.cloneWithNewIds() }
            )
        }
        val next = remapped + _flows.value
        _flows.value = next
        _activeFlowId.value = remapped.first().id
        saveInternal(next)
        remapped
    }
}

package com.chindec.trainer.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.RoutineStepEntity
import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.IntField
import com.chindec.trainer.ui.components.NumberField
import com.chindec.trainer.ui.components.OptionalNumberField
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditableStep(val key: Long, val step: RoutineStepEntity)

data class EditorState(
    val loaded: Boolean = false,
    val routine: RoutineEntity = RoutineEntity(name = "New routine"),
    val steps: List<EditableStep> = emptyList(),
)

class RoutineEditorViewModel(private val c: AppContainer, private val routineId: Long) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()
    val grips: StateFlow<List<GripEntity>> =
        c.repo.observeGrips().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var nextKey = 1L

    init {
        viewModelScope.launch {
            if (routineId != 0L) {
                val r = c.repo.routine(routineId)
                val steps = c.repo.steps(routineId)
                if (r != null) _state.value = EditorState(true, r, steps.map { EditableStep(nextKey++, it) })
                else _state.update { it.copy(loaded = true) }
            } else {
                _state.update { it.copy(loaded = true) }
            }
        }
    }

    fun setName(n: String) = _state.update { it.copy(routine = it.routine.copy(name = n)) }
    fun setDescription(d: String) = _state.update { it.copy(routine = it.routine.copy(description = d)) }

    fun addStep() {
        val grip = grips.value.firstOrNull()?.id ?: 0L
        val last = _state.value.steps.lastOrNull()?.step
        val step = last?.copy(id = 0) ?: RoutineStepEntity(
            routineId = routineId, orderIndex = 0, gripId = grip, setType = SetType.WORK.name, sets = 3,
            targetPctLow = 80.0, targetPctHigh = 85.0,
        )
        _state.update { it.copy(steps = it.steps + EditableStep(nextKey++, step)) }
    }

    fun updateStep(key: Long, f: (RoutineStepEntity) -> RoutineStepEntity) = _state.update { st ->
        st.copy(steps = st.steps.map { if (it.key == key) it.copy(step = f(it.step)) else it })
    }

    fun removeStep(key: Long) = _state.update { st -> st.copy(steps = st.steps.filterNot { it.key == key }) }

    fun move(key: Long, delta: Int) = _state.update { st ->
        val list = st.steps.toMutableList()
        val i = list.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@update st
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        st.copy(steps = list)
    }

    fun save(onDone: () -> Unit) {
        val st = _state.value
        viewModelScope.launch {
            c.repo.saveRoutine(st.routine.copy(name = st.routine.name.ifBlank { "Routine" }), st.steps.map { it.step })
            onDone()
        }
    }
}

@Composable
fun RoutineEditorScreen(container: AppContainer, routineId: Long, onBack: () -> Unit) {
    val vm: RoutineEditorViewModel = viewModel { RoutineEditorViewModel(container, routineId) }
    val st by vm.state.collectAsStateWithLifecycle()
    val grips by vm.grips.collectAsStateWithLifecycle()

    ScreenScaffold(
        title = if (routineId == 0L) "New routine" else "Edit routine",
        topLevel = false,
        onBack = onBack,
        actions = { TextButton(onClick = { vm.save(onBack) }, enabled = st.loaded) { Text("SAVE") } },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(st.routine.name, vm::setName, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            }
            item {
                OutlinedTextField(st.routine.description, vm::setDescription, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            }
            itemsIndexed(st.steps, key = { _, s -> s.key }) { index, es ->
                StepEditor(index, es, grips, vm)
            }
            item {
                Button(onClick = vm::addStep, modifier = Modifier.fillMaxWidth()) { Text("Add step") }
            }
        }
    }
}

@Composable
private fun StepEditor(index: Int, es: EditableStep, grips: List<GripEntity>, vm: RoutineEditorViewModel) {
    val s = es.step
    val key = es.key
    SectionCard("Step ${index + 1}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GripPicker(grips, s.gripId, Modifier.weight(1f)) { id -> vm.updateStep(key) { it.copy(gripId = id) } }
            IconButton(onClick = { vm.move(key, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
            IconButton(onClick = { vm.move(key, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
            IconButton(onClick = { vm.removeStep(key) }) { Icon(Icons.Filled.Delete, "Delete step") }
        }
        ChipRow(
            listOf(SetType.WARMUP, SetType.WORK),
            enumOrNull<SetType>(s.setType),
            label = { it.label },
            onSelect = { t -> vm.updateStep(key) { it.copy(setType = t.name) } },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField("Sets", s.sets, { v -> vm.updateStep(key) { it.copy(sets = v) } }, Modifier.weight(1f), min = 1)
            NumberField("Target % low", s.targetPctLow, { v -> vm.updateStep(key) { it.copy(targetPctLow = v) } }, Modifier.weight(1f))
            NumberField("Target % high", s.targetPctHigh, { v -> vm.updateStep(key) { it.copy(targetPctHigh = v) } }, Modifier.weight(1f))
        }
        OutlinedTextField(
            value = s.progressionPct,
            onValueChange = { v -> vm.updateStep(key) { it.copy(progressionPct = v) } },
            label = { Text("Per-set progression % (optional, e.g. 40,60,80)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OptionalNumberField(
            "Manual max kg (blank = latest baseline test)",
            s.manualMaxKg,
            { v -> vm.updateStep(key) { it.copy(manualMaxKg = v) } },
            Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Ramp s", s.rampSec, { v -> vm.updateStep(key) { it.copy(rampSec = v) } }, Modifier.weight(1f))
            NumberField("Hold s", s.holdSec, { v -> if (v > 0) vm.updateStep(key) { it.copy(holdSec = v) } }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField("Rest s", s.restSec, { v -> vm.updateStep(key) { it.copy(restSec = v) } }, Modifier.weight(1f))
            IntField("Hand switch s", s.switchSec, { v -> vm.updateStep(key) { it.copy(switchSec = v) } }, Modifier.weight(1f))
        }
        Text("Hand sequence", style = MaterialTheme.typography.labelLarge)
        ChipRow(
            HandSequence.entries.toList(),
            enumOrNull<HandSequence>(s.handSequence),
            label = { it.label },
            onSelect = { h -> vm.updateStep(key) { it.copy(handSequence = h.name) } },
        )
    }
}

@Composable
private fun GripPicker(grips: List<GripEntity>, selected: Long, modifier: Modifier, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(grips.firstOrNull { it.id == selected }?.name ?: "Choose grip")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            grips.forEach { g ->
                DropdownMenuItem(text = { Text("${g.name} (${g.localName})") }, onClick = {
                    onSelect(g.id)
                    open = false
                })
            }
        }
    }
}

package com.chindec.trainer.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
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
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.gripName
import com.chindec.trainer.ui.components.handSequenceRes
import com.chindec.trainer.ui.components.setTypeRes
import com.chindec.trainer.ui.theme.AppTheme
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
    val routine: RoutineEntity = RoutineEntity(name = ""),
    val steps: List<EditableStep> = emptyList(),
    /** Set once Save/Delete is tapped, so a second tap cannot store the routine twice. */
    val saving: Boolean = false,
)

class RoutineEditorViewModel(private val c: AppContainer, private val routineId: Long) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()
    val grips: StateFlow<List<GripEntity>> = c.repo.observeGrips().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var nextKey = 1L

    init {
        viewModelScope.launch {
            val r = if (routineId != 0L) c.repo.routine(routineId) else null
            if (r != null) {
                _state.value = EditorState(true, r, c.repo.steps(routineId).map { EditableStep(nextKey++, it) })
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
            routineId = 0, orderIndex = 0, gripId = grip, setType = SetType.WORK.name, sets = 3,
            targetPctLow = 80.0, targetPctHigh = 85.0, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45,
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
        val tmp = list[i]
        list[i] = list[j]
        list[j] = tmp
        st.copy(steps = list)
    }

    fun save(defaultName: String, onDone: () -> Unit) {
        val st = _state.value
        if (st.saving || !st.loaded) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            // Built-in routines are never overwritten: saving one creates an editable copy.
            val r = if (st.routine.isPreset) RoutineEntity(name = st.routine.name, description = st.routine.description) else st.routine
            c.repo.saveRoutine(r.copy(name = r.name.ifBlank { defaultName }), st.steps.map { it.step })
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true) }
        val r = _state.value.routine
        viewModelScope.launch {
            if (r.id != 0L && !r.isPreset) c.repo.deleteRoutine(r.id)
            onDone()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineEditorScreen(container: AppContainer, routineId: Long, onBack: () -> Unit) {
    val vm: RoutineEditorViewModel = viewModel(key = "edit-$routineId") { RoutineEditorViewModel(container, routineId) }
    val st by vm.state.collectAsStateWithLifecycle()
    val grips by vm.grips.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val defaultName = stringResource(R.string.routine_default_name)

    ScreenScaffold(
        title = stringResource(if (routineId == 0L) R.string.new_routine else R.string.edit_routine),
        topLevel = false,
        onBack = onBack,
        showProfile = false,
        actions = {
            if (st.routine.id != 0L && !st.routine.isPreset) {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete)) }
            }
            TextButton(onClick = { vm.save(defaultName, onBack) }, enabled = st.loaded && st.steps.isNotEmpty() && !st.saving) {
                Text(stringResource(R.string.action_save))
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(st.routine.name, vm::setName, label = { Text(stringResource(R.string.name)) }, modifier = Modifier.fillMaxWidth())
            }
            item {
                OutlinedTextField(st.routine.description, vm::setDescription, label = { Text(stringResource(R.string.description)) }, modifier = Modifier.fillMaxWidth())
            }
            item {
                Text(stringResource(R.string.editor_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(st.steps, key = { _, s -> s.key }) { index, es -> StepEditor(index, es, grips, vm) }
            item {
                OutlinedButton(onClick = vm::addStep, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(R.string.add_step))
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_routine_title)) },
            text = { Text(stringResource(R.string.delete_routine_text)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun StepEditor(index: Int, es: EditableStep, grips: List<GripEntity>, vm: RoutineEditorViewModel) {
    val s = es.step
    val key = es.key
    val type = enumOrNull<SetType>(s.setType) ?: SetType.WORK
    Panel(title = stringResource(R.string.step_n, index + 1)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GripPicker(grips, s.gripId, Modifier.weight(1f)) { id -> vm.updateStep(key) { it.copy(gripId = id) } }
            IconButton(onClick = { vm.move(key, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.move_up)) }
            IconButton(onClick = { vm.move(key, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.move_down)) }
            IconButton(onClick = { vm.removeStep(key) }) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete), tint = AppTheme.colors.bad) }
        }
        ChipRow(
            options = listOf(SetType.WARMUP, SetType.WORK, SetType.TEST),
            selected = type,
            onSelect = { t -> vm.updateStep(key) { it.copy(setType = t.name) } },
        ) { stringResource(setTypeRes(it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField(stringResource(R.string.sets), s.sets, { v -> vm.updateStep(key) { it.copy(sets = v) } }, Modifier.weight(1f), min = 1, max = 50)
            IntField(stringResource(R.string.reps_per_set), s.repsPerSet, { v -> vm.updateStep(key) { it.copy(repsPerSet = v) } }, Modifier.weight(1f), min = 1, max = 50)
        }
        if (type != SetType.TEST) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(stringResource(R.string.target_low), s.targetPctLow, { v -> vm.updateStep(key) { it.copy(targetPctLow = v) } }, Modifier.weight(1f), suffix = "%")
                NumberField(stringResource(R.string.target_high), s.targetPctHigh, { v -> vm.updateStep(key) { it.copy(targetPctHigh = v) } }, Modifier.weight(1f), suffix = "%")
            }
            OutlinedTextField(
                value = s.progressionPct,
                onValueChange = { v -> vm.updateStep(key) { it.copy(progressionPct = v) } },
                label = { Text(stringResource(R.string.progression)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OptionalNumberField(
                stringResource(R.string.manual_max),
                s.manualMaxKg,
                { v -> vm.updateStep(key) { it.copy(manualMaxKg = v) } },
                Modifier.fillMaxWidth(),
                suffix = "kg",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(stringResource(R.string.ramp_s), s.rampSec, { v -> if (v >= 0) vm.updateStep(key) { it.copy(rampSec = v) } }, Modifier.weight(1f), suffix = "s")
            NumberField(stringResource(R.string.hold_s), s.holdSec, { v -> if (v > 0) vm.updateStep(key) { it.copy(holdSec = v) } }, Modifier.weight(1f), suffix = "s")
            if (s.repsPerSet > 1) {
                IntField(stringResource(R.string.off_s), s.repRestSec, { v -> vm.updateStep(key) { it.copy(repRestSec = v) } }, Modifier.weight(1f), suffix = "s")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField(stringResource(R.string.switch_s), s.switchSec, { v -> vm.updateStep(key) { it.copy(switchSec = v) } }, Modifier.weight(1f), suffix = "s")
            IntField(stringResource(R.string.rest_s), s.restSec, { v -> vm.updateStep(key) { it.copy(restSec = v) } }, Modifier.weight(1f), suffix = "s")
        }
        Text(stringResource(R.string.hand_sequence), style = MaterialTheme.typography.labelLarge)
        ChipRow(
            options = HandSequence.entries.toList(),
            selected = enumOrNull<HandSequence>(s.handSequence),
            onSelect = { h -> vm.updateStep(key) { it.copy(handSequence = h.name) } },
        ) { stringResource(handSequenceRes(it)) }
    }
}

@Composable
private fun GripPicker(grips: List<GripEntity>, selected: Long, modifier: Modifier, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(grips.firstOrNull { it.id == selected }?.let { gripName(it) } ?: stringResource(R.string.choose_grip))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            grips.forEach { g ->
                DropdownMenuItem(text = { Text(gripName(g)) }, onClick = {
                    onSelect(g.id)
                    open = false
                })
            }
        }
    }
}

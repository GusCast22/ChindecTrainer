package com.chindec.trainer.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.fmtEdit
import kotlinx.coroutines.launch

@Composable
fun RoutinesScreen(container: AppContainer, onEdit: (Long) -> Unit, onRun: (Long) -> Unit) {
    val routinesFlow = remember { container.repo.observeRoutines() }
    val stepsFlow = remember { container.repo.observeAllSteps() }
    val gripsFlow = remember { container.repo.observeGrips() }
    val routines by routinesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val steps by stepsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val grips by gripsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<RoutineEntity?>(null) }

    ScreenScaffold(
        title = "Training routines",
        topLevel = true,
        actions = { IconButton(onClick = { onEdit(0L) }) { Icon(Icons.Filled.Add, contentDescription = "New routine") } },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (routines.isEmpty()) item { Text("No routines yet. Tap + to create one.") }
            items(routines, key = { it.id }) { r ->
                val rs = steps.filter { it.routineId == r.id }
                SectionCard(r.name) {
                    if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodySmall)
                    rs.forEach { s ->
                        val grip = grips.firstOrNull { it.id == s.gripId }?.name ?: "Grip #${s.gripId}"
                        val type = enumOrNull<SetType>(s.setType)?.label ?: s.setType
                        val pct = if (s.progressionPct.isNotBlank()) "${s.progressionPct}%"
                        else "${fmtEdit(s.targetPctLow)}–${fmtEdit(s.targetPctHigh)}%"
                        Text(
                            "• $type · $grip: ${s.sets} × ${fmtEdit(s.holdSec)} s @ $pct, ramp ${fmtEdit(s.rampSec)} s, rest ${s.restSec} s",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onRun(r.id) }, modifier = Modifier.weight(1f)) { Text("Start") }
                        OutlinedButton(onClick = { onEdit(r.id) }) { Text("Edit") }
                        TextButton(onClick = { toDelete = r }) { Text("Delete") }
                    }
                }
            }
        }
    }

    toDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete routine?") },
            text = { Text("\"${r.name}\" will be removed. Session history is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { container.repo.deleteRoutine(r.id) }
                    toDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

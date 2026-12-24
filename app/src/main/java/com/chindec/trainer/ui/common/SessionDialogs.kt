package com.chindec.trainer.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.theme.ForceColors

fun painColor(p: PainStatus): Color = when (p) {
    PainStatus.GREEN -> ForceColors.good
    PainStatus.AMBER -> ForceColors.warn
    PainStatus.RED -> ForceColors.bad
}

/** Traffic-light pain check-in with its guidance. */
@Composable
fun PainCheckIn(selected: PainStatus?, onSelect: (PainStatus?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipRow(
            options = listOf<PainStatus?>(null) + PainStatus.entries,
            selected = selected,
            label = { it?.label ?: "Skip" },
            onSelect = onSelect,
        )
        if (selected != null) {
            Text(selected.description, style = MaterialTheme.typography.bodySmall)
            Banner(selected.advice, painColor(selected))
        }
    }
}

@Composable
fun FinishSessionDialog(
    initialPain: PainStatus?,
    initialFreshness: Freshness? = null,
    onConfirm: (Freshness?, PainStatus?, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var freshness by remember { mutableStateOf(initialFreshness) }
    var pain by remember { mutableStateOf(initialPain) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Finish session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Condition", style = MaterialTheme.typography.labelLarge)
                ChipRow(
                    options = listOf<Freshness?>(null) + Freshness.entries,
                    selected = freshness,
                    label = { it?.label ?: "—" },
                    onSelect = { freshness = it },
                )
                Text("Pain check-in", style = MaterialTheme.typography.labelLarge)
                PainCheckIn(pain) { pain = it }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(freshness, pain, notes.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

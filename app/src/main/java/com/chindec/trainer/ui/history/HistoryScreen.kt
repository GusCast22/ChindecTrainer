package com.chindec.trainer.ui.history

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.common.painColor
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.LabeledSwitch
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.TrendChart
import com.chindec.trainer.ui.components.TrendSeries
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtDateTime
import com.chindec.trainer.ui.theme.ForceColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val BOM = "\uFEFF"

private fun exportFileName(): String =
    "chindec_history_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".csv"

private fun shareCsv(context: Context, csv: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, exportFileName())
    file.writeText(BOM + csv, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Chindec Trainer history")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share CSV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun HistoryScreen(container: AppContainer) {
    val vm: HistoryViewModel = viewModel { HistoryViewModel(container) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<Long?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = vm.buildCsv()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write((BOM + csv).toByteArray(Charsets.UTF_8)) }
                    }.isSuccess
                }
                Toast.makeText(context, if (ok) "CSV saved" else "Could not save the CSV", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ScreenScaffold(title = "History & progress", topLevel = true) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard("Filters") {
                    ChipRow(listOf<Long?>(null) + ui.profiles.map { it.id }, ui.filter.profileId, label = { id ->
                        if (id == null) "All profiles" else ui.profiles.firstOrNull { it.id == id }?.name ?: "?"
                    }, onSelect = vm::setProfile)
                    ChipRow(listOf<Long?>(null) + ui.grips.map { it.id }, ui.filter.gripId, label = { id ->
                        if (id == null) "All grips" else ui.grips.firstOrNull { it.id == id }?.name ?: "?"
                    }, onSelect = vm::setGrip)
                    ChipRow(listOf<Hand?>(null) + Hand.entries, ui.filter.hand, label = { it?.label ?: "Both hands" }, onSelect = vm::setHand)
                    LabeledSwitch("Show % body weight", ui.filter.showPctBw, vm::setPctBw)
                }
            }
            item {
                val unit = if (ui.filter.showPctBw) "%" else " kg"
                SectionCard("Progression · ${ui.trendGripName ?: "no tests yet"}") {
                    Text("Best test peak per session", style = MaterialTheme.typography.labelLarge)
                    TrendChart(series = handSeries(ui.peak, "peak"), unit = unit)
                    Text("Best sustained average per session", style = MaterialTheme.typography.labelLarge)
                    TrendChart(series = handSeries(ui.avg, "avg"), unit = unit)
                    Text("L/R asymmetry (red line = 10% threshold)", style = MaterialTheme.typography.labelLarge)
                    val asym = ui.asymmetry.map { it.t to it.value }
                    val threshold = if (asym.isEmpty()) emptyList() else listOf(
                        asym.first().first to StrengthMath.ASYMMETRY_THRESHOLD_PCT,
                        asym.last().first to StrengthMath.ASYMMETRY_THRESHOLD_PCT,
                    )
                    TrendChart(
                        series = listOf(
                            TrendSeries("Asymmetry %", Color(0xFFFFD54F), asym),
                            TrendSeries("10%", ForceColors.bad, threshold, dashed = true),
                        ),
                        unit = "%",
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { saveLauncher.launch(exportFileName()) }, modifier = Modifier.weight(1f)) { Text("Export CSV…") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val csv = vm.buildCsv()
                            runCatching { shareCsv(context, csv) }.onFailure {
                                Toast.makeText(context, "Share failed: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Share CSV") }
                }
            }
            if (ui.sessions.isEmpty()) item { Text("No sessions yet.") }
            items(ui.sessions, key = { it.session.id }) { v -> SessionItem(v) { toDelete = v.session.id } }
        }
    }

    toDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete session?") },
            text = { Text("This permanently removes the session and its pulls from this phone.") },
            confirmButton = { TextButton(onClick = { vm.deleteSession(id); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

private fun handSeries(data: Map<Hand, List<TrendPoint>>, what: String): List<TrendSeries> =
    data.entries.sortedBy { it.key.ordinal }.map { (h, pts) ->
        TrendSeries("${h.label} $what", if (h == Hand.LEFT) ForceColors.left else ForceColors.right, pts.map { it.t to it.value })
    }

@Composable
private fun SessionItem(v: SessionView, onDelete: () -> Unit) {
    val s = v.session
    SectionCard(title = null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${fmtDateTime(s.startedAt)} · ${enumOrNull<SessionType>(s.type)?.label ?: s.type}" +
                    (s.routineName?.let { " · $it" } ?: ""),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete session") }
        }
        val tags = listOfNotNull(
            "${s.profileName} · BW ${fmt(s.bodyWeightKg)} kg",
            enumOrNull<Freshness>(s.freshness)?.label,
            if (s.loadFactor < 1.0) "load ×${fmt(s.loadFactor, 2)}" else null,
        ).joinToString(" · ")
        Text(tags, style = MaterialTheme.typography.bodySmall)
        enumOrNull<PainStatus>(s.painStatus)?.let { p -> Banner("Pain: ${p.label} – ${p.advice}", painColor(p)) }
        if (s.notes.isNotBlank()) Text("Notes: ${s.notes}", style = MaterialTheme.typography.bodySmall)
        v.pulls.forEach { p ->
            val pct = StrengthMath.pctBodyWeight(p.peakKg, s.bodyWeightKg)
            val type = enumOrNull<SetType>(p.setType)?.label ?: p.setType
            val target = p.targetKg?.let { " · target ${fmt(it)}" } ?: ""
            Text(
                "${p.gripName} ${p.hand} · $type ${p.setIndex}: peak ${fmt(p.peakKg)} kg (${fmt(pct, 0)}% BW) · avg ${fmt(p.avgKg)}$target",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        v.asymmetry.forEach { (gripId, pct) ->
            val name = v.pulls.firstOrNull { it.gripId == gripId }?.gripName ?: "Grip"
            val flagged = pct > StrengthMath.ASYMMETRY_THRESHOLD_PCT
            Text(
                "$name L/R asymmetry: ${fmt(pct, 1)}%" + if (flagged) " ⚠ > 10%: lead with the weaker hand" else "",
                color = if (flagged) ForceColors.warn else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

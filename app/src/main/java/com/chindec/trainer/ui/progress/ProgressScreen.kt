package com.chindec.trainer.ui.progress

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.StrengthRow
import com.chindec.trainer.data.StrengthSummary
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.Kpi
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.LocalNav
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.EmptyNote
import com.chindec.trainer.ui.components.HistoryChart
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionHeader
import com.chindec.trainer.ui.components.SegmentedToggle
import com.chindec.trainer.ui.components.SeriesKey
import com.chindec.trainer.ui.components.StrengthPanel
import com.chindec.trainer.ui.components.TrendChart
import com.chindec.trainer.ui.components.TrendPoint
import com.chindec.trainer.ui.components.TrendSeries
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtDateTime
import com.chindec.trainer.ui.components.fmtShortDate
import com.chindec.trainer.ui.components.gripName
import com.chindec.trainer.ui.components.gripNameFor
import com.chindec.trainer.ui.components.handRes
import com.chindec.trainer.ui.components.painRes
import com.chindec.trainer.ui.components.plural
import com.chindec.trainer.ui.components.routineTitle
import com.chindec.trainer.ui.report.fmtLoad
import com.chindec.trainer.ui.report.kpiDelta
import com.chindec.trainer.ui.report.tutParts
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TrendMetric { PEAK, AVG }
enum class TrendUnit { KG, PCT_BW }

class ProgressActions(
    val onOpenSession: (Long) -> Unit = {},
    val onShareCsv: () -> Unit = {},
    val onSaveCsv: () -> Unit = {},
    val onOpenRewards: () -> Unit = {},
)

@Composable
fun ProgressScreen(container: AppContainer) {
    val vm: ProgressViewModel = viewModel { ProgressViewModel(container) }
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val pulls by vm.pulls.collectAsStateWithLifecycle()
    val past by vm.past.collectAsStateWithLifecycle()
    val grips by container.grips.collectAsStateWithLifecycle()
    val baselines by container.baselines.collectAsStateWithLifecycle()
    val profile by container.activeProfile.collectAsStateWithLifecycle()
    val routines by remember { container.repo.observeRoutines() }.collectAsStateWithLifecycle(emptyList())
    val gamification by container.gamification.collectAsStateWithLifecycle()
    val unseen by container.unseenBadges.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = runCatching {
                    val csv = vm.exportCsv()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                            ?: error("no output stream for $uri")
                    }
                }.isSuccess
                Toast.makeText(context, if (ok) R.string.export_saved else R.string.export_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val rows = remember(grips, baselines, profile) { StrengthSummary.rows(grips, baselines, profile?.bodyWeightKg ?: 0.0) }
    ProgressContent(
        rows = rows,
        grips = grips,
        sessions = sessions,
        pulls = pulls,
        routines = routines,
        actions = ProgressActions(
            onOpenSession = nav.openSession,
            onShareCsv = {
                scope.launch {
                    try {
                        shareCsv(context, vm.exportCsv())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A full disk or an unreadable database must not take the app down.
                        Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSaveCsv = {
                try {
                    saveLauncher.launch(exportFileName())
                } catch (e: ActivityNotFoundException) {
                    // No document provider on this device: sharing still works.
                    Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenRewards = nav.openRewards,
        ),
        gamification = gamification,
        newBadges = unseen.size,
        past = past,
    )
}

private fun exportFileName(): String =
    "chindec_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".csv"

private suspend fun shareCsv(context: Context, csv: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        File(dir, exportFileName()).apply { writeText(csv, Charsets.UTF_8) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.export_subject))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share_csv)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ProgressContent(
    rows: List<StrengthRow>,
    grips: List<GripEntity>,
    sessions: List<SessionEntity>,
    pulls: List<PullEntity>,
    routines: List<RoutineEntity>,
    actions: ProgressActions,
    nowMs: Long = System.currentTimeMillis(),
    gamification: Gamification? = null,
    newBadges: Int = 0,
    past: List<PastSession> = emptyList(),
) {
    var menu by remember { mutableStateOf(false) }
    var gripId by rememberSaveable { mutableStateOf<Long?>(null) }
    var metric by rememberSaveable { mutableStateOf(TrendMetric.PEAK) }
    var unit by rememberSaveable { mutableStateOf(TrendUnit.KG) }
    val selectedGrip = grips.firstOrNull { it.id == gripId } ?: grips.firstOrNull()
    val bySession = remember(pulls) { pulls.groupBy { it.sessionId } }
    ScreenScaffold(
        title = stringResource(R.string.tab_progress),
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.export_csv)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_share_csv)) }, onClick = { menu = false; actions.onShareCsv() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_save_csv)) }, onClick = { menu = false; actions.onSaveCsv() })
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (gamification != null) {
                item(key = "log") { TrainingLogPanel(gamification, actions.onOpenRewards) }
                item(key = "calendar") { CalendarPanel(gamification) }
                item(key = "badges") { BadgesSummaryPanel(gamification, newBadges, actions.onOpenRewards) }
            }
            item { StrengthPanel(rows = rows, nowMs = nowMs) }
            if (gamification != null && gamification.records.isNotEmpty()) {
                item(key = "records") { RecordsPanel(gamification, grips) }
            }
            item {
                Panel(title = stringResource(R.string.max_trend)) {
                    ChipRow(options = grips, selected = selectedGrip, onSelect = { gripId = it.id }) { gripName(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SegmentedToggle(listOf(TrendMetric.PEAK, TrendMetric.AVG), metric, { metric = it }, Modifier.weight(1f)) {
                            stringResource(if (it == TrendMetric.PEAK) R.string.peak else R.string.avg_sustained)
                        }
                        SegmentedToggle(listOf(TrendUnit.KG, TrendUnit.PCT_BW), unit, { unit = it }, Modifier.weight(1f)) {
                            stringResource(if (it == TrendUnit.KG) R.string.unit_kg else R.string.unit_pct_bw)
                        }
                    }
                    val series = if (selectedGrip == null) emptyList() else trendSeries(selectedGrip.id, sessions, pulls, metric, unit)
                    if (series.all { it.points.isEmpty() }) {
                        EmptyNote(stringResource(R.string.trend_empty))
                    } else {
                        TrendChart(series, Modifier.fillMaxWidth().height(190.dp), decimals = 0)
                        Legend()
                    }
                }
            }
            item {
                Panel(title = stringResource(R.string.asymmetry_trend)) {
                    val pts = if (selectedGrip == null) emptyList() else asymmetryPoints(selectedGrip.id, pulls)
                    if (pts.isEmpty()) {
                        EmptyNote(stringResource(R.string.asym_trend_empty))
                    } else {
                        TrendChart(
                            listOf(TrendSeries(AppTheme.colors.warn, pts)),
                            Modifier.fillMaxWidth().height(150.dp),
                            reference = StrengthMath.ASYMMETRY_THRESHOLD_PCT,
                            minScale = 15.0,
                        )
                        Text(stringResource(R.string.asym_trend_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(key = "routine-history") { RoutineHistoryPanel(past, sessions, routines, actions.onOpenSession) }
            item { SectionHeader(stringResource(R.string.sessions)) }
            if (sessions.isEmpty()) item { EmptyNote(stringResource(R.string.sessions_empty)) }
            items(sessions, key = { it.id }) { s ->
                SessionCard(s, bySession[s.id].orEmpty(), grips, routines) { actions.onOpenSession(s.id) }
            }
        }
    }
}

/** The hands by line, marker shape and name: the two colors alone are hard to tell apart for some. */
@Composable
private fun Legend() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Hand.entries.forEach { h -> SeriesKey(AppTheme.colors.hand(h), stringResource(handRes(h)), square = h == Hand.RIGHT) }
    }
}

/**
 * One routine's sessions over time: pick the routine (the latest one done, unless
 * [initialRoutineId]) and the number to follow.
 */
@Composable
internal fun RoutineHistoryPanel(
    past: List<PastSession>,
    sessions: List<SessionEntity>,
    routines: List<RoutineEntity>,
    onOpenSession: (Long) -> Unit,
    initialRoutineId: Long? = null,
    initialKpi: Kpi = Kpi.FORCE,
) {
    val done = remember(past) { SessionAnalysis.routinesDone(past) }
    var routineId by rememberSaveable { mutableStateOf(initialRoutineId) }
    var kpi by rememberSaveable { mutableStateOf(initialKpi) }
    Panel(title = stringResource(R.string.routine_history)) {
        if (done.isEmpty()) {
            EmptyNote(stringResource(R.string.routine_history_empty))
        } else {
            val selected = done.firstOrNull { it == routineId } ?: done.first()
            ChipRow(done, selected, { routineId = it }) { id ->
                routines.firstOrNull { it.id == id }?.let { routineTitle(it) }
                    ?: sessions.firstOrNull { it.routineId == id }?.routineName
                    ?: stringResource(R.string.session_training)
            }
            val points = remember(past, selected) { SessionAnalysis.routineHistory(selected, past) }
            // Accuracy and time in zone only where some session had a target to match.
            val metrics = listOf(Kpi.FORCE, Kpi.ACCURACY, Kpi.IN_ZONE, Kpi.LOAD).filter { k -> points.any { it.kpis.value(k) != null } }
            val metric = if (kpi in metrics) kpi else Kpi.FORCE
            SegmentedToggle(metrics, metric, { kpi = it }, Modifier.fillMaxWidth()) {
                stringResource(
                    when (it) {
                        Kpi.FORCE -> R.string.kpi_force_short
                        Kpi.ACCURACY -> R.string.accuracy
                        Kpi.LOAD -> R.string.kpi_load
                        Kpi.IN_ZONE -> R.string.in_zone
                        Kpi.TUT -> R.string.under_tension
                    },
                )
            }
            val values = points.mapNotNull { p -> p.kpis.value(metric)?.let { TrendPoint(p.startedAt, it) } }
            if (values.isNotEmpty()) {
                HistoryChart(
                    values,
                    Modifier.fillMaxWidth().height(170.dp),
                    ceiling = if (metric == Kpi.IN_ZONE || metric == Kpi.ACCURACY) 100.0 else null,
                    axisLabel = { v, d -> if (metric == Kpi.LOAD) fmtLoad(v) else fmt(v, d) },
                    valueLabel = { kpiValue(metric, it) },
                )
                val n = values.size
                val since = plural(R.plurals.routine_sessions_since, n, n, fmtShortDate(values.first().tMs))
                val change = if (n >= 2) stringResource(R.string.routine_latest, kpiDelta(metric, values[n - 1].value - values[n - 2].value)) else null
                Text(
                    listOfNotNull(since, change).joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { onOpenSession(points.last().sessionId) }) { Text(stringResource(R.string.action_open_latest)) }
            }
        }
    }
}

/** A KPI's value with its unit, as the chart labels it. */
private fun kpiValue(k: Kpi, v: Double): String = when (k) {
    Kpi.FORCE -> fmt(v, 1) + " kg"
    Kpi.LOAD -> fmtLoad(v) + " kg·s"
    Kpi.ACCURACY, Kpi.IN_ZONE -> fmt(v, 0) + " %"
    Kpi.TUT -> tutParts(v).let { (n, u) -> "$n $u" }
}

/** Per test session: best value per hand for one grip. */
@Composable
private fun trendSeries(gripId: Long, sessions: List<SessionEntity>, pulls: List<PullEntity>, metric: TrendMetric, unit: TrendUnit): List<TrendSeries> {
    val bw = sessions.associate { it.id to it.bodyWeightKg }
    val tests = pulls.filter { it.gripId == gripId && it.setType == SetType.TEST.name }.groupBy { it.sessionId }
    return Hand.entries.map { h ->
        val points = tests.mapNotNull { (sid, list) ->
            val hp = list.filter { it.hand == h.code }
            if (hp.isEmpty()) return@mapNotNull null
            val kg = if (metric == TrendMetric.PEAK) hp.maxOf { it.peakKg } else hp.maxOf { it.avgKg }
            val v = if (unit == TrendUnit.KG) kg else StrengthMath.pctBodyWeight(kg, bw[sid] ?: 0.0) ?: return@mapNotNull null
            TrendPoint(hp.maxOf { it.timestamp }, v)
        }
        TrendSeries(AppTheme.colors.hand(h), points, square = h == Hand.RIGHT)
    }
}

private fun asymmetryPoints(gripId: Long, pulls: List<PullEntity>): List<TrendPoint> =
    pulls.filter { it.gripId == gripId && it.setType == SetType.TEST.name }.groupBy { it.sessionId }.mapNotNull { (_, list) ->
        val l = list.filter { it.hand == Hand.LEFT.code }.maxOfOrNull { it.peakKg } ?: return@mapNotNull null
        val r = list.filter { it.hand == Hand.RIGHT.code }.maxOfOrNull { it.peakKg } ?: return@mapNotNull null
        StrengthMath.asymmetryPct(l, r)?.let { TrendPoint(list.maxOf { it.timestamp }, it) }
    }

@Composable
private fun SessionCard(s: SessionEntity, pulls: List<PullEntity>, grips: List<GripEntity>, routines: List<RoutineEntity>, onOpen: () -> Unit) {
    val routine = routines.firstOrNull { it.id == s.routineId }
    val title = when {
        routine != null -> routineTitle(routine)
        s.routineName != null -> s.routineName
        s.type == SessionType.TEST.name -> stringResource(R.string.session_test)
        else -> stringResource(R.string.session_training)
    }
    Panel(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    fmtDateTime(s.startedAt) + " · " + stringResource(R.string.pulls_count, pulls.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val pain = enumOrNull<PainStatus>(s.painStatus)
            if (pain != null) {
                Pill(
                    stringResource(painRes(pain)),
                    when (pain) {
                        PainStatus.GREEN -> AppTheme.colors.good
                        PainStatus.AMBER -> AppTheme.colors.warn
                        PainStatus.RED -> AppTheme.colors.bad
                    },
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.open_session),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        pulls.groupBy { it.gripId }.forEach { (gid, list) ->
            val l = list.filter { it.hand == Hand.LEFT.code }.maxOfOrNull { it.peakKg }
            val r = list.filter { it.hand == Hand.RIGHT.code }.maxOfOrNull { it.peakKg }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(gripNameFor(gid, list.first().gripName, grips), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.best_lr, fmt(l, 1), fmt(r, 1)), style = MaterialTheme.typography.bodySmall)
                if (l != null && r != null) {
                    StrengthMath.asymmetry(l, r)?.let { a ->
                        Spacer(Modifier.width(6.dp))
                        Pill(stringResource(R.string.asym_pill, fmt(a.pct, 0)), if (a.flagged) AppTheme.colors.warn else AppTheme.colors.good)
                    }
                }
            }
        }
    }
}

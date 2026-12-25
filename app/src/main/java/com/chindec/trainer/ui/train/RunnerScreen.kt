package com.chindec.trainer.ui.train

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.ui.LocalChrome
import com.chindec.trainer.ui.LocalNav
import com.chindec.trainer.ui.common.CheckInFields
import com.chindec.trainer.ui.common.CheckInState
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BannerKind
import com.chindec.trainer.ui.components.ConnectionBanner
import com.chindec.trainer.ui.components.EmptyNote
import com.chindec.trainer.ui.components.ForceGauge
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.MeterBar
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.PhaseRing
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SegmentedToggle
import com.chindec.trainer.ui.components.StatTile
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtClock
import com.chindec.trainer.ui.components.handRes
import com.chindec.trainer.ui.components.setTypeRes
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily
import kotlin.math.ceil

class RunnerActions(
    val onStart: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onSave: (Freshness?, PainStatus?, String) -> Unit = { _, _, _ -> },
    val onDiscard: () -> Unit = {},
    val onLoad: (Double) -> Unit = {},
    val onWarmup: (Boolean) -> Unit = {},
    val onTestGrip: (Long) -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
fun RunnerScreen(container: AppContainer, routineId: Long?, testGripId: Long?, onClose: () -> Unit) {
    val vm: RunnerViewModel = viewModel(key = "run-$routineId-$testGripId") { RunnerViewModel(container, routineId, testGripId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val liveKg by container.force.liveKg.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    val needsConfirm = state.running || (state.phase == RunPhase.DONE && !state.finished && state.results.any { !it.skipped })
    BackHandler(enabled = needsConfirm) { confirmExit = true }
    KeepScreenOn()
    RunnerContent(
        state = state,
        liveKg = liveKg,
        link = LocalChrome.current.link,
        actions = RunnerActions(
            onStart = vm::start,
            onPause = vm::pause,
            onResume = vm::resume,
            onSkip = vm::skip,
            onFinish = vm::finishEarly,
            onSave = vm::save,
            onDiscard = vm::discard,
            onLoad = vm::setLoadFactor,
            onWarmup = vm::setWarmup,
            onTestGrip = { nav.testGrip(it) },
            onBack = { if (needsConfirm) confirmExit = true else onClose() },
        ),
    )
    if (confirmExit) {
        val running = state.running
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(if (running) R.string.exit_running_title else R.string.exit_done_title)) },
            text = { Text(stringResource(if (running) R.string.exit_running_text else R.string.exit_done_text)) },
            confirmButton = {
                if (running) {
                    TextButton(onClick = { confirmExit = false; vm.finishEarly() }) { Text(stringResource(R.string.action_finish_review)) }
                } else {
                    TextButton(onClick = { confirmExit = false; vm.discard() }) { Text(stringResource(R.string.action_discard)) }
                }
            },
            dismissButton = {
                Row {
                    if (running) TextButton(onClick = { confirmExit = false; vm.discard() }) { Text(stringResource(R.string.action_discard)) }
                    TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.action_keep_going)) }
                }
            },
        )
    }
}

@Composable
private fun phaseColor(state: RunnerState, liveKg: Double?): Color {
    val colors = AppTheme.colors
    val rep = state.current
    return when (state.phase) {
        RunPhase.COUNTDOWN -> colors.brand
        RunPhase.RAMP, RunPhase.HOLD -> if (rep == null) colors.brand else zoneColor(rep, liveKg)
        RunPhase.REST -> colors.rest
        RunPhase.DONE -> colors.good
        RunPhase.SETUP -> MaterialTheme.colorScheme.background
    }
}

/** Green in the target zone, amber below, red above; hand color for max-effort pulls. */
@Composable
fun zoneColor(rep: PlannedRep, kg: Double?): Color {
    val colors = AppTheme.colors
    val low = rep.targetLowKg
    val high = rep.targetHighKg
    return when {
        rep.isMaxEffort -> colors.hand(rep.hand)
        kg == null || low == null || high == null -> colors.brand
        kg < low -> colors.warn
        kg > high -> colors.bad
        else -> colors.good
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunnerContent(state: RunnerState, liveKg: Double?, link: LinkState, actions: RunnerActions) {
    val base = MaterialTheme.colorScheme.background
    val tint = phaseColor(state, liveKg)
    val bg by animateColorAsState(
        if (state.phase == RunPhase.SETUP) base else lerp(base, tint, 0.10f),
        label = "phaseBackground",
    )
    ScreenScaffold(
        title = state.title,
        topLevel = false,
        onBack = actions.onBack,
        showProfile = state.phase == RunPhase.SETUP,
        containerColor = bg,
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            when {
                state.loading -> Unit
                state.notFound -> EmptyNote(stringResource(R.string.routine_not_found))
                state.phase == RunPhase.SETUP -> RunnerSetup(state, link, actions)
                state.phase == RunPhase.DONE -> RunnerSummary(state, actions)
                else -> RunnerActive(state, liveKg, tint, actions)
            }
        }
    }
}

// ---------------------------------------------------------------- setup

@Composable
private fun RunnerSetup(state: RunnerState, link: LinkState, actions: RunnerActions) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.description.isNotBlank()) {
            item { Text(state.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.duration), "~" + ((state.estimatedSec + 59) / 60), Modifier.weight(1f), unit = "min")
                StatTile(stringResource(R.string.pulls), state.reps.size.toString(), Modifier.weight(1f))
                StatTile(
                    state.profileName.ifBlank { stringResource(R.string.user) },
                    fmt(state.bodyWeightKg, 1),
                    Modifier.weight(1f),
                    unit = "kg",
                )
            }
        }
        item { ConnectionBanner(link) }
        items(state.missingMax, key = { it.gripId }) { m ->
            Banner(
                text = stringResource(R.string.no_max_text),
                title = stringResource(R.string.no_max_title, m.gripName),
                kind = BannerKind.WARN,
                actionLabel = stringResource(R.string.action_test),
                onAction = { actions.onTestGrip(m.gripId) },
            )
        }
        if (state.warmupAvailable) item { WarmupToggle(state, actions) }
        item { PlanPreview(state.reps) }
        if (!state.isTestOnly) {
            item {
                Panel(title = stringResource(R.string.todays_load)) {
                    SegmentedToggle(
                        options = listOf(0.9, 0.95, 1.0),
                        selected = state.loadFactor,
                        onSelect = actions.onLoad,
                        modifier = Modifier.fillMaxWidth(),
                    ) { stringResource(R.string.pct_value, fmt(it * 100, 0)) }
                    Text(stringResource(R.string.todays_load_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item { Banner(stringResource(R.string.max_test_hint), kind = BannerKind.INFO) }
        }
        item {
            Button(
                onClick = actions.onStart,
                enabled = state.reps.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun WarmupToggle(state: RunnerState, actions: RunnerActions) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.warmup_toggle), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.warmup_toggle_hint, state.warmupPulls, (state.warmupSec + 59) / 60),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = state.includeWarmup, onCheckedChange = actions.onWarmup)
        }
    }
}

@Composable
private fun PlanPreview(reps: List<PlannedRep>) {
    Panel(title = stringResource(R.string.plan)) {
        if (reps.isEmpty()) Text(stringResource(R.string.plan_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val groups = reps.groupBy { it.stepIndex }
        groups.values.forEachIndexed { gi, list ->
            if (gi > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val first = list.first()
            val main = list.filter { it.setType != SetType.EXTRA }.ifEmpty { list }
            val sets = main.maxOf { it.setNumber }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(first.gripName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Pill(stringResource(setTypeRes(first.setType)), setTypeColor(first.setType))
            }
            val structure = if (first.repsPerSet > 1) {
                val onSec = fmt(first.rampSec + first.holdSec, 0)
                stringResource(R.string.plan_sets_reps, sets, first.repsPerSet, onSec, main.first().restAfterSec)
            } else {
                stringResource(R.string.plan_sets_hold, sets, fmt(first.holdSec, 0))
            }
            val firstHand = first.hand
            val perSetPct = main.filter { it.hand == firstHand && it.repNumber == 1 }.map { (it.pctLow + it.pctHigh) / 2 }.distinct()
            val intensity = when {
                first.isMaxEffort -> stringResource(R.string.intensity_max_effort)
                perSetPct.size > 1 -> perSetPct.joinToString(" → ") { fmt(it, 0) } + " %"
                else -> stringResource(R.string.pct_range, fmt(first.pctLow, 0), fmt(first.pctHigh, 0))
            }
            Text("$structure · $intensity", style = MaterialTheme.typography.bodyMedium)
            main.map { it.hand }.distinct().forEach { hand ->
                val hr = main.filter { it.hand == hand }
                val low = hr.mapNotNull { it.targetLowKg }.minOrNull()
                val high = hr.mapNotNull { it.targetHighKg }.maxOrNull()
                val max = hr.firstNotNullOfOrNull { it.maxKg }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HandBadge(hand, size = 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            first.isMaxEffort && max != null -> stringResource(R.string.plan_beat, fmt(max, 1))
                            first.isMaxEffort -> stringResource(R.string.plan_first_test)
                            low != null && high != null -> stringResource(R.string.kg_range, fmt(low, 1), fmt(high, 1))
                            else -> stringResource(R.string.plan_no_max)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (list.any { it.setType == SetType.EXTRA }) {
                val weak = list.first { it.setType == SetType.EXTRA }.hand
                Text(
                    stringResource(R.string.plan_extra_set, stringResource(handRes(weak)).lowercase()),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.warn,
                )
            }
        }
    }
}

@Composable
fun setTypeColor(t: SetType): Color = when (t) {
    SetType.TEST -> AppTheme.colors.bad
    SetType.WARMUP -> AppTheme.colors.rest
    SetType.WORK -> AppTheme.colors.brand
    SetType.EXTRA -> AppTheme.colors.warn
}

// ---------------------------------------------------------------- active

@Composable
private fun RunnerActive(state: RunnerState, liveKg: Double?, phaseColor: Color, actions: RunnerActions) {
    val current = state.current ?: return
    val resting = state.phase == RunPhase.REST
    val rep = if (resting) state.next ?: current else current
    val pulling = state.phase == RunPhase.RAMP || state.phase == RunPhase.HOLD
    val colors = AppTheme.colors
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.pull_n_of, current.index + 1, state.reps.size),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(fmtClock(state.elapsedSec), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MeterBar((current.index + if (resting) 1f else 0f) / state.reps.size.coerceAtLeast(1), colors.brand, height = 6.dp)

            Row(verticalAlignment = Alignment.CenterVertically) {
                HandBadge(rep.hand, size = 46.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    if (resting) {
                        Text(stringResource(R.string.next_up), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(stringResource(handRes(rep.hand)), style = MaterialTheme.typography.headlineSmall, color = colors.hand(rep.hand))
                    Text(
                        rep.gripName + " · " + setLine(rep),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Pill(stringResource(setTypeRes(rep.setType)), setTypeColor(rep.setType))
            }

            if (state.paused) Banner(stringResource(R.string.paused_hint), kind = BannerKind.INFO, title = stringResource(R.string.paused))

            val total = state.phaseTotalMs.coerceAtLeast(1L)
            val secLeft = ceil(state.phaseRemainingMs / 1000.0).toInt()
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PhaseRing(
                    progress = state.phaseRemainingMs.toFloat() / total,
                    color = phaseColor,
                    modifier = Modifier.size(256.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            phaseLabel(state, current),
                            style = MaterialTheme.typography.titleMedium,
                            color = phaseColor,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                        )
                        if (pulling) {
                            Text(fmt(liveKg ?: 0.0, 1), fontFamily = NumeralFamily, fontSize = 66.sp, color = phaseColor)
                            Text(stringResource(R.string.kg_and_seconds, secLeft), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(fmtClock(secLeft), fontFamily = NumeralFamily, fontSize = 76.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(stringResource(R.string.seconds_word), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            TargetLine(state, rep)
            val best = listOfNotNull(rep.maxKg, state.sessionBest(rep.gripId, rep.hand)).maxOrNull()
            val scale = listOfNotNull(rep.targetHighKg?.times(1.3), best?.times(1.15), state.repPeakKg * 1.1, liveKg?.times(1.1), 20.0).max()
            ForceGauge(
                valueKg = if (pulling) liveKg else null,
                scaleMaxKg = scale,
                zoneLow = rep.targetLowKg,
                zoneHigh = rep.targetHighKg,
                peakKg = if (pulling) state.repPeakKg else null,
                referenceKg = if (rep.isMaxEffort) best else null,
                color = if (pulling) phaseColor else colors.idle,
            )
            if (pulling && state.bodyWeightKg > 0 && liveKg != null) {
                Text(
                    stringResource(R.string.pct_bw_value, fmt(StrengthMath.pctBodyWeight(liveKg, state.bodyWeightKg), 0)) +
                        "  ·  " + stringResource(R.string.peak_value, fmt(state.repPeakKg, 1)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val last = state.lastResult
            if (resting && last != null) LastPullCard(last)
        }
        // Controls stay at the bottom, within thumb reach.
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = if (state.paused) actions.onResume else actions.onPause, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (state.paused) R.string.action_resume else R.string.action_pause))
            }
            OutlinedButton(onClick = actions.onSkip, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (resting) R.string.action_skip_rest else R.string.action_skip_pull))
            }
            TextButton(onClick = actions.onFinish) { Text(stringResource(R.string.action_finish)) }
        }
    }
}

@Composable
private fun setLine(rep: PlannedRep): String {
    val set = stringResource(R.string.set_n_of, rep.setNumber, rep.totalSets)
    return if (rep.repsPerSet > 1) set + " · " + stringResource(R.string.rep_n_of, rep.repNumber, rep.repsPerSet) else set
}

@Composable
private fun phaseLabel(state: RunnerState, current: PlannedRep): String = stringResource(
    when (state.phase) {
        RunPhase.COUNTDOWN -> R.string.phase_get_ready
        RunPhase.RAMP -> R.string.phase_pull
        RunPhase.HOLD -> if (current.isMaxEffort) R.string.phase_max else R.string.phase_hold
        RunPhase.REST -> {
            val next = state.next
            if (next != null && next.gripId == current.gripId && next.hand != current.hand) R.string.phase_switch else R.string.phase_rest
        }
        else -> R.string.phase_rest
    },
)

@Composable
private fun TargetLine(state: RunnerState, rep: PlannedRep) {
    val text = when {
        rep.isMaxEffort -> {
            val best = listOfNotNull(rep.maxKg, state.sessionBest(rep.gripId, rep.hand)).maxOrNull()
            if (best != null) stringResource(R.string.target_beat, fmt(best, 1)) else stringResource(R.string.target_max_first)
        }
        rep.targetLowKg != null && rep.targetHighKg != null -> stringResource(
            R.string.target_zone,
            fmt(rep.targetLowKg, 1),
            fmt(rep.targetHighKg, 1),
            fmt(rep.pctLow, 0),
            fmt(rep.pctHigh, 0),
        )
        else -> stringResource(R.string.target_no_max, fmt((rep.pctLow + rep.pctHigh) / 2, 0))
    }
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun LastPullCard(r: RepResult) {
    Panel(title = stringResource(R.string.last_pull)) {
        if (r.skipped) {
            Text(stringResource(R.string.pull_skipped), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.peak), fmt(r.peakKg, 1), Modifier.weight(1f), unit = "kg")
                StatTile(stringResource(R.string.avg), fmt(r.avgKg, 1), Modifier.weight(1f), unit = "kg")
                if (r.timeInZonePct != null) {
                    StatTile(stringResource(R.string.in_zone), fmt(r.timeInZonePct, 0), Modifier.weight(1f), unit = "%", color = inZoneColor(r.timeInZonePct))
                }
            }
            if (r.newBest) Banner(stringResource(R.string.new_best_text), kind = BannerKind.GOOD, title = stringResource(R.string.new_best))
        }
    }
}

@Composable
fun inZoneColor(pct: Double): Color = when {
    pct >= 70 -> AppTheme.colors.good
    pct >= 40 -> AppTheme.colors.warn
    else -> AppTheme.colors.bad
}

// ---------------------------------------------------------------- summary

@Composable
private fun RunnerSummary(state: RunnerState, actions: RunnerActions) {
    val checkIn = remember { CheckInState() }
    val done = state.results.filter { !it.skipped }
    // Session results leave the warm-up out unless that is all there was.
    val main = done.filter { it.rep.setType != SetType.WARMUP }.ifEmpty { done }
    LazyColumn(
        // The notes field sits at the bottom: keep it above the keyboard.
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Panel {
                Text(stringResource(R.string.session_complete), style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.duration), fmtClock(state.elapsedSec), Modifier.weight(1f))
                    StatTile(stringResource(R.string.pulls), "${done.size}/${state.reps.size}", Modifier.weight(1f))
                    val zone = main.mapNotNull { it.timeInZonePct }
                    if (zone.isNotEmpty()) {
                        StatTile(stringResource(R.string.in_zone), fmt(zone.average(), 0), Modifier.weight(1f), unit = "%", color = inZoneColor(zone.average()))
                    }
                }
            }
        }
        if (done.isEmpty()) {
            item { Banner(stringResource(R.string.no_data_text), kind = BannerKind.WARN, title = stringResource(R.string.no_data_title)) }
            item {
                Button(onClick = actions.onDiscard, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_close)) }
            }
            return@LazyColumn
        }
        val tests = done.filter { it.rep.isMaxEffort }
        if (tests.isNotEmpty()) item { NewMaxPanel(tests) }
        item { ResultsByGrip(main) }
        item {
            Panel(title = stringResource(R.string.checkin_title)) { CheckInFields(checkIn) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.onDiscard, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_discard)) }
                Button(
                    onClick = { actions.onSave(checkIn.freshness ?: Freshness.FRESH, checkIn.pain ?: PainStatus.GREEN, checkIn.notes) },
                    enabled = !state.saving,
                    modifier = Modifier.weight(2f),
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}

@Composable
private fun NewMaxPanel(tests: List<RepResult>) {
    Panel(title = stringResource(R.string.test_results)) {
        tests.groupBy { it.rep.gripId }.values.forEach { list ->
            Text(list.first().rep.gripName, style = MaterialTheme.typography.titleSmall)
            Hand.entries.forEach { hand ->
                val hr = list.filter { it.rep.hand == hand }
                if (hr.isNotEmpty()) {
                    val best = hr.maxOf { it.peakKg }
                    val prev = hr.first().rep.maxKg
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HandBadge(hand, size = 22.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(fmt(best, 1) + " kg", fontFamily = NumeralFamily, fontSize = 22.sp, modifier = Modifier.weight(1f))
                        when {
                            prev == null -> Pill(stringResource(R.string.first_max), AppTheme.colors.good)
                            best > prev -> Pill("+" + fmt(best - prev, 1) + " kg", AppTheme.colors.good)
                            else -> Pill(fmt(best - prev, 1) + " kg", AppTheme.colors.warn)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.test_results_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ResultsByGrip(done: List<RepResult>) {
    Panel(title = stringResource(R.string.results)) {
        done.groupBy { it.rep.gripId }.values.forEachIndexed { i, list ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(list.first().rep.gripName, style = MaterialTheme.typography.titleSmall)
            Hand.entries.forEach { hand ->
                val hr = list.filter { it.rep.hand == hand }
                if (hr.isNotEmpty()) {
                    val zone = hr.mapNotNull { it.timeInZonePct }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HandBadge(hand, size = 22.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.result_line, hr.size, fmt(hr.maxOf { it.peakKg }, 1), fmt(hr.map { it.avgKg }.average(), 1)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (zone.isNotEmpty()) Pill(stringResource(R.string.in_zone_value, fmt(zone.average(), 0)), inZoneColor(zone.average()))
                    }
                }
            }
        }
    }
}

package com.chindec.trainer.ui.train

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.domain.TargetHint
import com.chindec.trainer.ui.LocalAppActions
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
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SegmentedToggle
import com.chindec.trainer.ui.components.StatTile
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtClock
import com.chindec.trainer.ui.components.handRes
import com.chindec.trainer.ui.components.phaseFill
import com.chindec.trainer.ui.components.setTypeRes
import com.chindec.trainer.ui.report.GripPanel
import com.chindec.trainer.ui.report.PullByPullHeader
import com.chindec.trainer.ui.report.SessionSummary
import com.chindec.trainer.ui.report.TargetHintBanner
import com.chindec.trainer.ui.report.accuracyColor
import com.chindec.trainer.ui.report.accuracyWord
import com.chindec.trainer.ui.report.biasWord
import com.chindec.trainer.ui.report.signed
import com.chindec.trainer.ui.report.steadyWord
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
    val onCloseRewards: () -> Unit = {},
    val onUseLook: (Look) -> Unit = {},
    val onEnableReminders: () -> Unit = {},
)

@Composable
fun RunnerScreen(container: AppContainer, routineId: Long?, testGripId: Long?, onClose: () -> Unit) {
    val vm: RunnerViewModel = viewModel(key = "run-$routineId-$testGripId") { RunnerViewModel(container, routineId, testGripId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val liveKg by container.force.liveKg.collectAsStateWithLifecycle()
    val look by container.look.collectAsStateWithLifecycle()
    val remindersOn by container.notificationsAllowed.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val system = LocalAppActions.current
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    val celebrating = state.rewards != null
    val needsConfirm = !celebrating &&
        (state.running || (state.phase == RunPhase.DONE && !state.finished && state.results.any { !it.skipped }))
    BackHandler(enabled = needsConfirm) { confirmExit = true }
    // The session is saved by then: back just leaves.
    BackHandler(enabled = celebrating) { vm.closeRewards() }
    KeepScreenOn()
    RunnerContent(
        state = state,
        liveKg = liveKg,
        link = LocalChrome.current.link,
        look = look,
        remindersOn = remindersOn,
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
            onBack = {
                when {
                    celebrating -> vm.closeRewards()
                    needsConfirm -> confirmExit = true
                    else -> onClose()
                }
            },
            onCloseRewards = vm::closeRewards,
            onUseLook = vm::useLook,
            onEnableReminders = system.requestNotifications,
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

/** The hand while getting ready, the force zone while pulling, calm neutral while resting. */
@Composable
private fun phaseColor(state: RunnerState, liveKg: Double?): Color {
    val colors = AppTheme.colors
    val rep = state.current
    return when (state.phase) {
        RunPhase.COUNTDOWN -> if (rep == null) colors.brand else colors.hand(rep.hand)
        RunPhase.RAMP, RunPhase.HOLD -> if (rep == null) colors.brand else zoneColor(rep, liveKg)
        RunPhase.REST -> colors.rest
        RunPhase.DONE -> colors.good
        RunPhase.SETUP -> MaterialTheme.colorScheme.background
    }
}

/** Green in the target zone, amber below, red above; the hand's color when there is no zone. */
@Composable
fun zoneColor(rep: PlannedRep, kg: Double?): Color {
    val colors = AppTheme.colors
    val low = rep.targetLowKg
    val high = rep.targetHighKg
    return when {
        rep.isMaxEffort -> colors.hand(rep.hand)
        kg == null || low == null || high == null -> colors.hand(rep.hand)
        kg < low -> colors.warn
        kg > high -> colors.bad
        else -> colors.good
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunnerContent(
    state: RunnerState,
    liveKg: Double?,
    link: LinkState,
    actions: RunnerActions,
    look: Look = Look.SLATE,
    remindersOn: Boolean = false,
) {
    val tint = phaseColor(state, liveKg)
    val active = !state.loading && !state.notFound && state.phase != RunPhase.SETUP && state.phase != RunPhase.DONE
    // The screen is the timer: the phase color fills it and drains as the phase runs out.
    val remaining = if (active) state.phaseRemainingMs.toFloat() / state.phaseTotalMs.coerceAtLeast(1L) else 0f
    val fill by animateColorAsState(tint, label = "phaseFill")
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val fillAlpha = when (state.phase) {
        RunPhase.RAMP, RunPhase.HOLD -> if (light) 0.20f else 0.26f
        RunPhase.COUNTDOWN -> if (light) 0.16f else 0.20f
        else -> if (light) 0.08f else 0.10f
    }
    ScreenScaffold(
        title = state.title,
        topLevel = false,
        onBack = actions.onBack,
        showProfile = state.phase == RunPhase.SETUP,
    ) { pad ->
        Box(
            Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()
                .then(if (active) Modifier.phaseFill(remaining, fill, fillAlpha) else Modifier),
        ) {
            when {
                state.loading -> Unit
                state.notFound -> EmptyNote(stringResource(R.string.routine_not_found))
                state.phase == RunPhase.SETUP -> RunnerSetup(state, link, actions)
                state.rewards != null -> RewardsCelebration(
                    rewards = state.rewards,
                    gripNames = state.reps.associate { it.gripId to it.gripName },
                    look = look,
                    remindersOn = remindersOn,
                    actions = actions,
                )
                state.phase == RunPhase.DONE -> RunnerSummary(state, actions)
                else -> RunnerActive(state, liveKg, tint, actions)
            }
        }
    }
}

// ---------------------------------------------------------------- setup

@Composable
private fun RunnerSetup(state: RunnerState, link: LinkState, actions: RunnerActions) {
    val bg = MaterialTheme.colorScheme.background
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            RunnerSetupList(state, link, actions, Modifier.fillMaxSize())
            // The plan fades out above the Start button instead of being cut off.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp)
                    .background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))),
            )
        }
        // Start stays within thumb reach however long the plan is.
        Button(
            onClick = actions.onStart,
            enabled = state.reps.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp).height(60.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RunnerSetupList(state: RunnerState, link: LinkState, actions: RunnerActions, modifier: Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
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
    }
}

@Composable
private fun WarmupToggle(state: RunnerState, actions: RunnerActions) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.warmup_toggle), style = MaterialTheme.typography.titleSmall)
                val minutes = (state.warmupSec + 59) / 60
                Text(
                    when {
                        state.allWarm -> stringResource(R.string.warmup_toggle_hint_warm, state.warmupPulls, minutes)
                        state.warmGrips > 0 -> stringResource(R.string.warmup_toggle_hint, state.warmupPulls, minutes) +
                            " " + stringResource(R.string.warmup_toggle_hint_some_warm)
                        else -> stringResource(R.string.warmup_toggle_hint, state.warmupPulls, minutes)
                    },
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
            // Both hands one after the other (only the countdown between), then the set's rest.
            val hands = main.map { it.hand }.distinct()
            val firstOfSet = main.lastOrNull { it.setNumber == 1 && it.hand == firstHand }
            if (hands.size == 2 && firstOfSet != null && firstOfSet.restAfterSec == 0) {
                val after = main.lastOrNull { it.setNumber == 1 && it.hand != firstHand }?.restAfterSec ?: 0
                Text(
                    if (sets > 1 && after > 0) {
                        stringResource(R.string.plan_back_to_back, if (after < 60) "$after s" else fmtClock(after) + " min")
                    } else {
                        stringResource(R.string.plan_back_to_back_only)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

/** Only the sets that need attention are colored: tests (all-out) and extra sets (weaker hand). */
@Composable
fun setTypeColor(t: SetType): Color = when (t) {
    SetType.TEST -> AppTheme.colors.bad
    SetType.WARMUP -> AppTheme.colors.idle
    SetType.WORK -> MaterialTheme.colorScheme.onSurface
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
    val secLeft = ceil(state.phaseRemainingMs / 1000.0).toInt()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.pull_n_of, current.index + 1, state.reps.size),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(fmtClock(state.elapsedSec), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MeterBar(
                    (current.index + if (resting) 1f else 0f) / state.reps.size.coerceAtLeast(1),
                    MaterialTheme.colorScheme.onSurface,
                    height = 4.dp,
                )
            }

            HandHeader(rep, next = resting)

            if (state.paused) Banner(stringResource(R.string.paused_hint), kind = BannerKind.INFO, title = stringResource(R.string.paused))

            // The phase and its numbers, big enough to read from the floor in the middle of a set.
            Column {
                Text(phaseLabel(state, current), style = MaterialTheme.typography.headlineMedium, color = phaseColor)
                Row(Modifier.fillMaxWidth()) {
                    if (pulling) {
                        BigNumeral(fmt(liveKg ?: 0.0, 1), 112.dp, Modifier.alignByBaseline())
                        UnitLabel("kg", Modifier.alignByBaseline())
                        Spacer(Modifier.weight(1f))
                        BigNumeral(secLeft.toString(), 64.dp, Modifier.alignByBaseline())
                        UnitLabel("s", Modifier.alignByBaseline())
                    } else {
                        // Under a minute the seconds alone read faster than a clock.
                        BigNumeral(if (secLeft < 60) secLeft.toString() else fmtClock(secLeft), 112.dp, Modifier.alignByBaseline())
                        if (secLeft < 60) UnitLabel("s", Modifier.alignByBaseline())
                    }
                }
                // A long rest gets a line to read, right under the clock; a hand switch is too short for one.
                if (resting && state.phaseTotalMs >= QUIP_MIN_REST_MS) {
                    Text(
                        stringResource(restQuips[current.index % restQuips.size]),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            val best = listOfNotNull(rep.maxKg, state.sessionBest(rep.gripId, rep.hand)).maxOrNull()
            val scale = listOfNotNull(rep.targetHighKg?.times(1.3), best?.times(1.15), state.repPeakKg * 1.1, liveKg?.times(1.1), 20.0).max()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ForceGauge(
                    valueKg = if (pulling) liveKg else null,
                    scaleMaxKg = scale,
                    zoneLow = rep.targetLowKg,
                    zoneHigh = rep.targetHighKg,
                    peakKg = if (pulling) state.repPeakKg else null,
                    referenceKg = if (rep.isMaxEffort) best else null,
                    targetKg = rep.targetMidKg,
                    color = if (pulling) phaseColor else colors.idle,
                    height = 44.dp,
                )
                TargetLine(state, rep)
                if (pulling && state.bodyWeightKg > 0 && liveKg != null) {
                    Text(
                        stringResource(R.string.pct_bw_value, fmt(StrengthMath.pctBodyWeight(liveKg, state.bodyWeightKg), 0)) +
                            "  ·  " + stringResource(R.string.peak_value, fmt(state.repPeakKg, 1)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val last = state.lastResult
            if (resting && last != null) {
                // Each hand's latest pull of the set just done (both, when they pulled back to back).
                RunnerViewModel.setResults(state.results, last).forEach { LastPullCard(it) }
            }
        }
        RunnerControls(state, resting, actions)
    }
}

private const val QUIP_MIN_REST_MS = 30_000L

private val restQuips = listOf(
    R.string.rest_quip_1,
    R.string.rest_quip_2,
    R.string.rest_quip_3,
    R.string.rest_quip_4,
    R.string.rest_quip_5,
    R.string.rest_quip_6,
    R.string.rest_quip_7,
    R.string.rest_quip_8,
)

/** Who pulls next and how: the hand is the biggest thing after the numbers. */
@Composable
private fun HandHeader(rep: PlannedRep, next: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HandBadge(rep.hand, size = 52.dp)
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            if (next) {
                Text(stringResource(R.string.next_up), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(handRes(rep.hand)), style = MaterialTheme.typography.headlineLarge, color = AppTheme.colors.hand(rep.hand))
            Text(rep.gripName, style = MaterialTheme.typography.titleMedium)
            Text(setLine(rep), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Pill(stringResource(setTypeRes(rep.setType)), setTypeColor(rep.setType))
    }
}

/** Display numerals are sized in dp: they are already huge and must not overflow with large system fonts. */
@Composable
private fun BigNumeral(text: String, size: Dp, modifier: Modifier = Modifier) {
    val textSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text,
        modifier,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = textSize,
        fontFamily = NumeralFamily,
        fontWeight = FontWeight.Bold,
        lineHeight = textSize,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun UnitLabel(text: String, modifier: Modifier = Modifier) {
    val textSize = with(LocalDensity.current) { 26.dp.toSp() }
    Text(
        text,
        modifier.padding(start = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = textSize,
        fontFamily = NumeralFamily,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

/** Controls stay at the bottom, within thumb reach, and big enough to hit with chalky fingers. */
@Composable
private fun RunnerControls(state: RunnerState, resting: Boolean, actions: RunnerActions) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tall = Modifier.height(56.dp)
        val pad = PaddingValues(horizontal = 12.dp)
        // Pause must stand out from the phase fill behind it, in both themes.
        val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
        val tonal = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (light) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        if (state.paused) {
            Button(onClick = actions.onResume, modifier = tall.weight(1f), contentPadding = pad) {
                Text(stringResource(R.string.action_resume), maxLines = 1)
            }
        } else {
            FilledTonalButton(onClick = actions.onPause, modifier = tall.weight(1f), contentPadding = pad, colors = tonal) {
                Text(stringResource(R.string.action_pause), maxLines = 1)
            }
        }
        OutlinedButton(onClick = actions.onSkip, modifier = tall.weight(1f), contentPadding = pad) {
            Text(stringResource(if (resting) R.string.action_skip_rest else R.string.action_skip_pull), textAlign = TextAlign.Center)
        }
        TextButton(onClick = actions.onFinish, modifier = tall, contentPadding = pad) {
            Text(stringResource(R.string.action_finish), maxLines = 1)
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

/**
 * A pull just done. With a target: how closely the hold matched it (how close, which way, how
 * steady), the plain numbers below; otherwise its peak and average.
 */
@Composable
private fun LastPullCard(r: RepResult) {
    Panel(title = stringResource(R.string.last_pull), trailing = { HandBadge(r.rep.hand, size = 24.dp) }) {
        val a = r.accuracy
        if (r.skipped) {
            Text(stringResource(R.string.pull_skipped), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (a != null) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                StatTile(
                    stringResource(R.string.accuracy),
                    fmt(a.accuracyPct, 0),
                    tile,
                    unit = "%",
                    color = accuracyColor(a.accuracyPct),
                    sub = accuracyWord(a.accuracyPct),
                )
                StatTile(stringResource(R.string.vs_target), signed(a.biasKg), tile, unit = "kg", sub = biasWord(a.biasPct))
                StatTile(stringResource(R.string.steadiness), "±" + fmt(a.wobbleKg, 1), tile, unit = "kg", sub = steadyWord(a.wobblePct))
            }
            Text(
                listOfNotNull(
                    stringResource(R.string.last_pull_detail, fmt(r.avgKg, 1), fmt(r.peakKg, 1)),
                    r.timeInZonePct?.let { stringResource(R.string.last_pull_zone, fmt(it, 0)) },
                ).joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    // What saving keeps, read the way a saved session is: the report and the comparisons agree.
    val kept = remember(state.results) { state.results.filter { it.kept } }
    val pulls = remember(kept) { kept.map { it.toReportPull() } }
    val report = remember(pulls) { SessionAnalysis.report(pulls) }
    val history = remember(pulls, state.past, state.routineId) {
        state.past?.let { SessionAnalysis.history(pulls, state.routineId, Long.MAX_VALUE, it) }
    }
    LazyColumn(
        // The notes field sits at the bottom: keep it above the keyboard.
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (kept.isEmpty()) {
            item {
                Panel {
                    Text(stringResource(R.string.session_complete), style = MaterialTheme.typography.headlineSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.duration), fmtClock(state.elapsedSec), Modifier.weight(1f))
                        StatTile(stringResource(R.string.pulls), "0/${state.reps.size}", Modifier.weight(1f))
                    }
                }
            }
            item { Banner(stringResource(R.string.no_data_text), kind = BannerKind.WARN, title = stringResource(R.string.no_data_title)) }
            item {
                Button(onClick = actions.onDiscard, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_close)) }
            }
            return@LazyColumn
        }
        item(key = "summary") {
            SessionSummary(
                report = report,
                history = history,
                title = stringResource(R.string.session_complete),
                durationSec = state.elapsedSec,
                pullsText = "${kept.size}/${state.reps.size}",
                compared = state.past != null,
            )
        }
        if (report.maxTest) item(key = "hint") { Banner(stringResource(R.string.test_results_hint), kind = BannerKind.INFO) }
        TargetHint.of(report.kpis.accuracy)?.let { hint -> item(key = "target-hint") { TargetHintBanner(hint) } }
        item(key = "pulls") { PullByPullHeader(report.maxTest) }
        items(report.grips, key = { "grip-${it.gripId}" }) { g -> GripPanel(g, g.gripName, history) }
        item(key = "checkin") {
            Panel(title = stringResource(R.string.checkin_title)) { CheckInFields(checkIn) }
        }
        item(key = "save") {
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

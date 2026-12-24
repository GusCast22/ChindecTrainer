package com.chindec.trainer.ui.train

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.ui.common.FinishSessionDialog
import com.chindec.trainer.ui.common.PainCheckIn
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BigForceReadout
import com.chindec.trainer.ui.components.ForceChart
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.LabeledSwitch
import com.chindec.trainer.ui.components.LinkStatusBar
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.theme.ForceColors

@Composable
fun RunnerScreen(container: AppContainer, routineId: Long, onExit: () -> Unit) {
    val vm: RunnerViewModel = viewModel { RunnerViewModel(container, routineId) }
    val st by vm.state.collectAsStateWithLifecycle()
    val link by container.force.link.collectAsStateWithLifecycle()

    LaunchedEffect(st.finished) { if (st.finished) onExit() }
    BackHandler(enabled = st.active) { vm.requestEnd() }
    KeepScreenOn()

    ScreenScaffold(
        title = st.routineName.ifBlank { "Session" },
        topLevel = false,
        onBack = { if (st.active) vm.requestEnd() else onExit() },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            when {
                st.loading -> Text("Loading…", Modifier.padding(16.dp))
                st.phase == Phase.SETUP -> SetupContent(st, link, vm)
                else -> ActiveContent(st, link, container, vm)
            }
        }
    }

    if (st.showFinish) {
        FinishSessionDialog(
            initialPain = st.pain,
            onConfirm = { f, p, n -> vm.finish(f, p, n) },
            onDismiss = vm::dismissFinish,
        )
    }
}

@Composable
private fun SetupContent(st: RunnerState, link: com.chindec.trainer.ble.LinkState, vm: RunnerViewModel) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { LinkStatusBar(link) }
        st.error?.let { e -> item { Banner(e, ForceColors.bad) } }
        item {
            SectionCard("Baselines (latest test, ${st.profile?.name ?: "no profile"})") {
                st.baselines.forEach { b ->
                    Text("${b.gripName}: L ${fmt(b.left)} kg · R ${fmt(b.right)} kg", fontWeight = FontWeight.SemiBold)
                    if (b.left == null || b.right == null) {
                        Text("Missing baseline: no target zone for the untested hand unless a manual max is set in the routine.", style = MaterialTheme.typography.bodySmall)
                    }
                    b.asym?.let { a -> Banner(a.recommendation, if (a.flagged) ForceColors.warn else ForceColors.good) }
                }
            }
        }
        item {
            SectionCard("Pain check-in (optional)") {
                PainCheckIn(st.pain, vm::setPain)
                LabeledSwitch(
                    "Reduce load 25%",
                    st.reduceLoad,
                    vm::setReduceLoad,
                    supporting = "Recommended for Amber: 20–30% less load or gentle extension only",
                )
                LabeledSwitch(
                    "Extra weak-side set",
                    st.extraWeakSet,
                    vm::setExtraWeakSet,
                    supporting = "Adds 1 gentle extra work set on the weaker hand when asymmetry > 10%",
                )
            }
        }
        item {
            if (st.pain == PainStatus.RED) {
                Banner("Red flag: do not train today. Stop and get the finger assessed.", ForceColors.bad)
            } else {
                Button(onClick = vm::start, modifier = Modifier.fillMaxWidth().height(72.dp)) {
                    Text("START SESSION", fontSize = 24.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        items(st.specs) { s ->
            Text(
                "• ${s.setType.label} · ${s.gripName}: ${s.sets} × ${fmt(s.holdSec, 0)} s, ramp ${fmt(s.rampSec, 1)} s, rest ${s.restSec} s · ${s.handSequence.label}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.COUNTDOWN -> ForceColors.warn
    Phase.RAMP -> Color(0xFF4FC3F7)
    Phase.HOLD -> ForceColors.good
    Phase.REST -> ForceColors.idle
    else -> ForceColors.idle
}

private fun repTitle(r: PlannedRep): String =
    "${r.gripName} · ${r.hand.label} · ${r.setType.label} ${r.setNumber}/${r.totalSets}"

private fun targetText(r: PlannedRep): String =
    if (r.targetLowKg != null && r.targetHighKg != null) {
        "Target ${fmt(r.targetLowKg)}–${fmt(r.targetHighKg)} kg (${fmt(r.pctLow, 0)}–${fmt(r.pctHigh, 0)}% max)"
    } else {
        "Target ${fmt(r.pctLow, 0)}–${fmt(r.pctHigh, 0)}% (no baseline: by feel)"
    }

@Composable
private fun ActiveContent(st: RunnerState, link: com.chindec.trainer.ble.LinkState, container: AppContainer, vm: RunnerViewModel) {
    val live by container.force.liveKg.collectAsStateWithLifecycle()
    val trace by container.force.trace.collectAsStateWithLifecycle()
    val rep = if (st.phase == Phase.REST) st.next ?: st.current else st.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LinkStatusBar(link, compact = true)
        if (st.painStop) {
            Banner("STOP: sharp pulley pain, swelling or a pop. End the session now and get it assessed.", ForceColors.bad)
        }
        if (st.phase == Phase.DONE) {
            SectionCard("Session complete") {
                st.results.forEach { r -> ResultLine(r) }
                Button(onClick = vm::requestEnd, modifier = Modifier.fillMaxWidth()) { Text("Finish & save") }
            }
            return@Column
        }
        Text(
            if (st.paused) "PAUSED" else st.phase.label,
            fontSize = 40.sp,
            fontWeight = FontWeight.Black,
            color = phaseColor(st.phase),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Text(
            fmt(st.remainingMs / 1000.0, if (st.phase == Phase.HOLD || st.phase == Phase.RAMP) 1 else 0) + " s",
            fontSize = 72.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
            progress = { if (st.phaseTotalMs > 0) 1f - st.remainingMs.toFloat() / st.phaseTotalMs else 0f },
            modifier = Modifier.fillMaxWidth(),
        )
        if (rep != null) {
            Text(
                (if (st.phase == Phase.REST) "Next: " else "") + repTitle(rep),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(targetText(rep), style = MaterialTheme.typography.titleMedium)
        }
        val low = rep?.targetLowKg
        val high = rep?.targetHighKg
        val kg = live
        val color = when {
            kg == null || low == null || high == null -> MaterialTheme.colorScheme.onSurface
            kg < low -> ForceColors.warn
            kg > high -> ForceColors.bad
            else -> ForceColors.good
        }
        BigForceReadout(kg, st.profile?.bodyWeightKg, color = color, size = 84.sp)
        ForceChart(trace, windowMs = 10_000L, zoneLowKg = low, zoneHighKg = high, height = 180.dp)
        st.results.lastOrNull()?.let { ResultLine(it) }
        Text("Rep ${st.index + 1} of ${st.reps.size}", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::togglePause, modifier = Modifier.weight(1f).height(56.dp)) {
                Text(if (st.paused) "Resume" else "Pause")
            }
            OutlinedButton(onClick = vm::skip, modifier = Modifier.weight(1f).height(56.dp)) {
                Text(if (st.phase == Phase.REST) "Skip rest" else "Skip rep")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.reportPain(PainStatus.AMBER) }, modifier = Modifier.weight(1f)) { Text("Pain: Amber") }
            Button(
                onClick = { vm.reportPain(PainStatus.RED) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ForceColors.bad),
            ) { Text("Pain: Red") }
            OutlinedButton(onClick = vm::requestEnd, modifier = Modifier.weight(1f)) { Text("End") }
        }
    }
}

@Composable
private fun ResultLine(r: RepResult) {
    val zone = r.inZonePct?.let { " · ${fmt(it, 0)}% in zone" } ?: ""
    val text = if (r.peakKg == null) {
        "${repTitle(r.rep)}: no force data received"
    } else {
        "${repTitle(r.rep)}: peak ${fmt(r.peakKg)} · avg ${fmt(r.avgKg)} kg$zone"
    }
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

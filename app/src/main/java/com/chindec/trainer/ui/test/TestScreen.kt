package com.chindec.trainer.ui.test

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.ui.common.FinishSessionDialog
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BigForceReadout
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.ForceChart
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.LinkStatusBar
import com.chindec.trainer.ui.components.MetricPair
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionCard
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.theme.ForceColors

@Composable
fun TestScreen(container: AppContainer) {
    val vm: TestViewModel = viewModel { TestViewModel(container) }
    val st by vm.state.collectAsStateWithLifecycle()
    val live by container.force.liveKg.collectAsStateWithLifecycle()
    val trace by container.force.trace.collectAsStateWithLifecycle()
    val link by container.force.link.collectAsStateWithLifecycle()
    val profile by vm.activeProfile.collectAsStateWithLifecycle()
    val grips by vm.grips.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val bw = profile?.bodyWeightKg

    LaunchedEffect(grips) {
        if (st.gripId == null || grips.none { it.id == st.gripId }) grips.firstOrNull()?.let { vm.selectGrip(it.id) }
    }
    KeepScreenOn()

    ScreenScaffold(title = "Strength test", topLevel = true) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LinkStatusBar(link) }
            item {
                SectionCard(title = null) {
                    Text(
                        "Profile: ${profile?.name ?: "—"} · BW ${fmt(bw, 1)} kg" +
                            if (settings.decoder.tareKg != 0.0) " · tare ${fmt(settings.decoder.tareKg, 2)} kg" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    BigForceReadout(live, bw)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::tare, modifier = Modifier.weight(1f).height(56.dp)) {
                            Text("TARE / ZERO", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = container.force::clearTare, modifier = Modifier.height(56.dp)) { Text("Clear tare") }
                    }
                }
            }
            item { ForceChart(trace, windowMs = 12_000L) }
            item {
                SectionCard("Grip & hand") {
                    ChipRow(grips.map { it.id }, st.gripId, label = { id -> grips.firstOrNull { it.id == id }?.name ?: "?" }, onSelect = vm::selectGrip)
                    grips.firstOrNull { it.id == st.gripId }?.let {
                        Text("${it.localName} · ${it.description}", style = MaterialTheme.typography.bodySmall)
                    }
                    ChipRow(Hand.entries.toList(), st.hand, label = { "${it.label} hand" }, onSelect = vm::selectHand)
                    ChipRow(listOf<Freshness?>(null) + Freshness.entries, st.freshness, label = { it?.label ?: "Condition: —" }, onSelect = vm::setFreshness)
                }
            }
            item { RecorderCard(st, bw, vm) }
            if (st.sessionPulls.isNotEmpty()) {
                item { SessionCard(st, bw, vm) }
            }
        }
    }

    if (st.showFinish) {
        FinishSessionDialog(
            initialPain = null,
            initialFreshness = st.freshness,
            onConfirm = { f, p, n -> vm.finishSession(f, p, n) },
            onDismiss = vm::dismissFinish,
        )
    }
}

@Composable
private fun RecorderCard(st: TestState, bw: Double?, vm: TestViewModel) {
    SectionCard("Max pull") {
        when (st.rec) {
            RecState.IDLE -> {
                Text("Arm the test, then pull smoothly for ~5–7 s. The pull starts automatically above the threshold and ends when you let go.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = vm::arm, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Text("ARM TEST", fontSize = 22.sp, fontWeight = FontWeight.Black)
                }
            }
            RecState.ARMED -> {
                Text("Waiting for the pull…", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = vm::cancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
            RecState.RECORDING -> {
                Text("Recording · peak ${fmt(st.runningPeak, 1)} kg", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = ForceColors.good)
                Button(
                    onClick = vm::stop,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForceColors.bad),
                ) { Text("STOP", fontSize = 22.sp, fontWeight = FontWeight.Black) }
            }
            RecState.RESULT -> {
                val r = st.result
                if (r == null) {
                    Text("No pull detected above the threshold.")
                    OutlinedButton(onClick = vm::discard, modifier = Modifier.fillMaxWidth()) { Text("OK") }
                } else {
                    Row(Modifier.fillMaxWidth()) {
                        MetricPair("Peak", r.peakKg, bw, Modifier.weight(1f))
                        MetricPair("Sustained avg", r.avgKg, bw, Modifier.weight(1f))
                    }
                    Text(
                        "Pull ${fmt(r.durationSec, 1)} s · avg window ${fmt((r.windowEndMs - r.windowStartMs) / 1000.0, 1)} s (ramp excluded) · ${r.sampleCount} samples",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ForceChart(st.recorded, windowMs = maxOf(3_000L, r.pullEndMs - r.pullStartMs + 1_000L), height = 140.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::save, modifier = Modifier.weight(1f).height(56.dp)) {
                            Text("Save (${st.hand.label})", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = vm::discard, modifier = Modifier.height(56.dp)) { Text("Discard") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(st: TestState, bw: Double?, vm: TestViewModel) {
    SectionCard("This session") {
        st.sessionPulls.forEach { p ->
            val pct = bw?.let { StrengthMath.pctBodyWeight(p.peakKg, it) }
            Text("${p.gripName} · ${p.hand} #${p.setIndex}: peak ${fmt(p.peakKg)} kg (${fmt(pct, 0)}% BW) · avg ${fmt(p.avgKg)} kg")
        }
        st.asymmetry.forEach { a ->
            Spacer(Modifier.height(4.dp))
            Text(
                "${a.gripName}: L ${fmt(a.result.leftKg)} / R ${fmt(a.result.rightKg)} kg → ${fmt(a.result.pct, 1)}% asymmetry",
                fontWeight = FontWeight.SemiBold,
            )
            Banner(a.result.recommendation, if (a.result.flagged) ForceColors.warn else ForceColors.good)
        }
        FilledTonalButton(onClick = vm::requestFinish, modifier = Modifier.fillMaxWidth().align(Alignment.CenterHorizontally)) {
            Text("Finish session")
        }
    }
}

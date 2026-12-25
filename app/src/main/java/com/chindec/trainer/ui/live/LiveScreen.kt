package com.chindec.trainer.ui.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.ui.LocalChrome
import com.chindec.trainer.ui.common.CheckInFields
import com.chindec.trainer.ui.common.CheckInState
import com.chindec.trainer.ui.components.ChipRow
import com.chindec.trainer.ui.components.ConnectionBanner
import com.chindec.trainer.ui.components.ForceChart
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.KeepScreenOn
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.StatTile
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.gripName
import com.chindec.trainer.ui.components.gripNameFor
import com.chindec.trainer.ui.components.handRes
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily

class LiveActions(
    val onGrip: (Long) -> Unit = {},
    val onSave: (Hand) -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onDelete: (Long) -> Unit = {},
    val onTare: () -> Unit = {},
    val onResetPeak: () -> Unit = {},
    val onFinish: (Freshness?, PainStatus?, String) -> Unit = { _, _, _ -> },
)

@Composable
fun LiveScreen(container: AppContainer) {
    val vm: LiveViewModel = viewModel { LiveViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val liveKg by container.force.liveKg.collectAsStateWithLifecycle()
    val trace by container.force.trace.collectAsStateWithLifecycle()
    val grips by container.grips.collectAsStateWithLifecycle()
    val baselines by container.baselines.collectAsStateWithLifecycle()
    val profile by container.activeProfile.collectAsStateWithLifecycle()
    KeepScreenOn()
    LifecycleStartEffect(vm) {
        vm.setActive(true)
        onStopOrDispose { vm.setActive(false) }
    }
    LiveContent(
        state = state,
        liveKg = liveKg,
        trace = trace,
        grips = grips,
        baselines = baselines,
        bodyWeightKg = profile?.bodyWeightKg ?: 0.0,
        link = LocalChrome.current.link,
        actions = LiveActions(
            onGrip = vm::selectGrip,
            onSave = vm::savePending,
            onDiscard = vm::discardPending,
            onDelete = vm::deleteSaved,
            onTare = container.force::tare,
            onResetPeak = vm::resetPeak,
            onFinish = vm::finish,
        ),
    )
}

@Composable
fun LiveContent(
    state: LiveState,
    liveKg: Double?,
    trace: List<ForceSample>,
    grips: List<GripEntity>,
    baselines: BaselineSet,
    bodyWeightKg: Double,
    link: LinkState,
    actions: LiveActions,
) {
    var finishing by remember { mutableStateOf(false) }
    ScreenScaffold(title = stringResource(R.string.tab_live)) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ConnectionBanner(link) }
            item { Readout(state, liveKg, bodyWeightKg, link, actions) }
            item {
                Panel(contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
                    ForceChart(trace, Modifier.fillMaxWidth().height(160.dp), windowMs = 10_000L)
                }
            }
            item {
                ChipRow(
                    options = grips,
                    selected = grips.firstOrNull { it.id == state.gripId },
                    onSelect = { actions.onGrip(it.id) },
                ) { gripName(it) }
            }
            val pending = state.pending
            if (pending != null) {
                item { PendingPull(pending, grips, baselines, bodyWeightKg, actions) }
            } else {
                item {
                    Text(
                        stringResource(R.string.live_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.saved.isNotEmpty()) {
                item { SessionPanel(state.saved, grips, actions) { finishing = true } }
            }
        }
    }
    if (finishing) {
        val checkIn = remember { CheckInState() }
        AlertDialog(
            onDismissRequest = { finishing = false },
            title = { Text(stringResource(R.string.finish_test_title)) },
            text = { CheckInFields(checkIn) },
            confirmButton = {
                TextButton(onClick = {
                    finishing = false
                    actions.onFinish(checkIn.freshness ?: Freshness.FRESH, checkIn.pain ?: PainStatus.GREEN, checkIn.notes)
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { finishing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Readout(state: LiveState, liveKg: Double?, bodyWeightKg: Double, link: LinkState, actions: LiveActions) {
    val receiving = link.status == LinkStatus.RECEIVING
    Panel {
        Row(Modifier.fillMaxWidth()) {
            // Sized in dp: already huge, it must not overflow with large system fonts.
            val big = with(LocalDensity.current) { 96.dp.toSp() }
            Text(
                if (receiving) fmt(liveKg, 1) else "––",
                Modifier.alignByBaseline(),
                fontFamily = NumeralFamily,
                fontSize = big,
                lineHeight = big,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(" kg", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Column(Modifier.align(Alignment.Bottom).padding(bottom = 14.dp), horizontalAlignment = Alignment.End) {
                val pct = if (receiving && liveKg != null) StrengthMath.pctBodyWeight(liveKg, bodyWeightKg) else null
                Text(stringResource(R.string.pct_bw_value, fmt(pct, 0)), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.pulling) stringResource(R.string.pulling) else stringResource(R.string.ready),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.pulling) AppTheme.colors.good else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            StatTile(
                stringResource(R.string.peak),
                fmt(state.peakKg, 1),
                Modifier.weight(1f),
                unit = "kg",
                sub = StrengthMath.pctBodyWeight(state.peakKg, bodyWeightKg)?.let { stringResource(R.string.pct_bw_value, fmt(it, 0)) },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = actions.onTare, enabled = receiving, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_tare)) }
                OutlinedButton(onClick = actions.onResetPeak, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_reset_peak)) }
            }
        }
    }
}

@Composable
private fun PendingPull(p: LivePull, grips: List<GripEntity>, baselines: BaselineSet, bodyWeightKg: Double, actions: LiveActions) {
    val grip = grips.firstOrNull { it.id == p.gripId }
    Panel(title = stringResource(R.string.pull_detected), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                stringResource(R.string.peak), fmt(p.peakKg, 1), Modifier.weight(1f), unit = "kg",
                sub = StrengthMath.pctBodyWeight(p.peakKg, bodyWeightKg)?.let { stringResource(R.string.pct_bw_value, fmt(it, 0)) },
            )
            StatTile(stringResource(R.string.avg), fmt(p.avgKg, 1), Modifier.weight(1f), unit = "kg")
            StatTile(stringResource(R.string.duration), fmt(p.durationSec, 1), Modifier.weight(1f), unit = "s")
        }
        ForceChart(
            p.samples,
            Modifier.fillMaxWidth().height(110.dp),
            highlightStartMs = p.windowStartMs,
            highlightEndMs = p.windowEndMs,
        )
        Text(
            stringResource(R.string.save_as_max_for, grip?.let { gripName(it) } ?: "–"),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Hand.entries.forEach { hand ->
                val max = grip?.let { baselines.latest[it.id to hand]?.kg }
                Button(
                    onClick = { actions.onSave(hand) },
                    enabled = grip != null,
                    modifier = Modifier.weight(1f).height(64.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppTheme.colors.hand(hand),
                        contentColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(handRes(hand)), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                max == null -> stringResource(R.string.first_max)
                                p.peakKg > max -> stringResource(R.string.new_max_delta, fmt(p.peakKg - max, 1))
                                else -> stringResource(R.string.current_max_value, fmt(max, 1))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Text(stringResource(R.string.save_as_max_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = actions.onDiscard) { Text(stringResource(R.string.action_discard)) }
    }
}

@Composable
private fun SessionPanel(saved: List<SavedPull>, grips: List<GripEntity>, actions: LiveActions, onFinish: () -> Unit) {
    Panel(title = stringResource(R.string.this_session)) {
        saved.groupBy { it.gripId }.forEach { (gripId, list) ->
            val l = list.filter { it.hand == Hand.LEFT }.maxOfOrNull { it.peakKg }
            val r = list.filter { it.hand == Hand.RIGHT }.maxOfOrNull { it.peakKg }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(gripNameFor(gripId, list.first().gripName, grips), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    stringResource(R.string.best_lr, fmt(l, 1), fmt(r, 1)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (l != null && r != null) {
                    val a = StrengthMath.asymmetry(l, r)
                    if (a != null) {
                        Spacer(Modifier.width(6.dp))
                        Pill(stringResource(R.string.asym_pill, fmt(a.pct, 0)), if (a.flagged) AppTheme.colors.warn else AppTheme.colors.good)
                    }
                }
            }
        }
        saved.asReversed().forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                HandBadge(s.hand, size = 22.dp)
                Spacer(Modifier.width(8.dp))
                Text(gripNameFor(s.gripId, s.gripName, grips), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.peak_avg_value, fmt(s.peakKg, 1), fmt(s.avgKg, 1)), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { actions.onDelete(s.id) }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_finish_test)) }
    }
}

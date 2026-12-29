package com.chindec.trainer.ui.train

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.RoutineStepEntity
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.data.StrengthRow
import com.chindec.trainer.data.StrengthSummary
import com.chindec.trainer.data.toSpec
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.WarmupProtocol
import com.chindec.trainer.ui.LocalChrome
import com.chindec.trainer.ui.LocalNav
import com.chindec.trainer.ui.components.ConnectionBanner
import com.chindec.trainer.ui.components.EmptyNote
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.SectionHeader
import com.chindec.trainer.ui.components.StreakCard
import com.chindec.trainer.ui.components.StrengthPanel
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.presetDescRes
import com.chindec.trainer.ui.components.routineDescription
import com.chindec.trainer.ui.components.routineTitle
import com.chindec.trainer.ui.components.routineTitleOf
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** What a routine card shows, derived from its steps and the user's maxes. */
data class RoutineSummary(
    val routine: RoutineEntity,
    val pulls: Int,
    val minutes: Int,
    val grips: Int,
    val maxEffort: Boolean,
    val lowPct: Double,
    val highPct: Double,
    val intermittent: Boolean,
    val warmup: Boolean,
)

fun summarize(
    routines: List<RoutineEntity>,
    steps: List<RoutineStepEntity>,
    baselines: BaselineSet,
    countdownSec: Int,
    /**
     * Grips switched on in Settings: built-in routines skip the others, and the default warm-up
     * needs their finger count. Null: keep every grip and leave the warm-up out.
     */
    activeGrips: List<GripEntity>? = null,
    /** Grips the user pulled hard on in the last 30 min: the default warm-up leaves them out. */
    warmGrips: Set<Long> = emptySet(),
): List<RoutineSummary> {
    val byRoutine = steps.groupBy { it.routineId }
    val activeIds = activeGrips?.map { it.id }?.toSet()
    val fingers = activeGrips.orEmpty().associate { it.id to it.fingers }
    return routines.map { r ->
        val all = byRoutine[r.id].orEmpty()
        val st = if (r.isPreset && activeIds != null) all.filter { it.gripId in activeIds } else all
        val specs = st.map { it.toSpec("") }
        val reps = RoutinePlanner.build(specs, baselines.maxes)
        // Pulls and time as pressing play runs it: with the built-in warm-up when that is on by default.
        val warmup = if (activeGrips != null && WarmupProtocol.recommended(specs)) {
            WarmupProtocol.steps(specs) { fingers[it] }.filter { it.gripId !in warmGrips }
        } else {
            emptyList()
        }
        val planned = if (warmup.isEmpty()) reps else WarmupProtocol.withTransition(RoutinePlanner.build(warmup + specs, baselines.maxes))
        // Intensity range of the main work (warm-up only when there is nothing else; max tests excluded).
        val notTest = st.filter { it.setType != SetType.TEST.name }
        val pcts = notTest.filter { it.setType != SetType.WARMUP.name }.ifEmpty { notTest }.flatMap { s ->
            RoutinePlanner.parseProgression(s.progressionPct).ifEmpty { listOf(s.targetPctLow, s.targetPctHigh) }
        }
        RoutineSummary(
            routine = r,
            pulls = planned.size,
            minutes = ((RoutinePlanner.estimateDurationSec(planned, countdownSec) + 59) / 60),
            grips = st.map { it.gripId }.distinct().size,
            maxEffort = reps.isNotEmpty() && reps.all { it.isMaxEffort },
            lowPct = pcts.minOrNull() ?: 0.0,
            highPct = pcts.maxOrNull() ?: 0.0,
            intermittent = st.any { it.repsPerSet > 1 },
            warmup = st.isNotEmpty() && st.all { it.setType == SetType.WARMUP.name },
        )
    }
}

class TrainActions(
    val onTestGrip: (GripEntity) -> Unit = {},
    val onTestAll: () -> Unit = {},
    val onTestTwoFingers: () -> Unit = {},
    val onRun: (RoutineEntity) -> Unit = {},
    val onEdit: (RoutineEntity) -> Unit = {},
    val onNew: () -> Unit = {},
    val onOpenRewards: () -> Unit = {},
)

@Composable
fun TrainScreen(container: AppContainer) {
    val profile by container.activeProfile.collectAsStateWithLifecycle()
    val grips by container.grips.collectAsStateWithLifecycle()
    val baselines by container.baselines.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val routines by remember { container.repo.observeRoutines() }.collectAsStateWithLifecycle(emptyList())
    val steps by remember { container.repo.observeAllSteps() }.collectAsStateWithLifecycle(emptyList())
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows = remember(grips, baselines, profile) { StrengthSummary.rows(grips, baselines, profile?.bodyWeightKg ?: 0.0) }
    // Read when the screen is shown (it is rebuilt on every return from a session).
    val hardPulls by container.warmGrips.lastHardPull.collectAsStateWithLifecycle()
    val warm = remember(hardPulls, profile?.id) { container.warmGrips.warm(profile?.id, SystemClock.elapsedRealtime()) }
    val summaries = remember(routines, steps, baselines, settings.countdownSec, grips, warm) {
        summarize(routines, steps, baselines, settings.countdownSec, grips, warm)
    }
    val gamification by container.gamification.collectAsStateWithLifecycle()
    val unseen by container.unseenBadges.collectAsStateWithLifecycle()
    fun runPreset(key: String) {
        routines.firstOrNull { it.presetKey == key }?.let { nav.runRoutine(it.id) }
    }
    TrainContent(
        profileName = profile?.name,
        rows = rows,
        summaries = summaries,
        link = LocalChrome.current.link,
        actions = TrainActions(
            onTestGrip = { nav.testGrip(it.id) },
            onTestAll = { runPreset(SeedData.MAX_TEST) },
            onTestTwoFingers = { runPreset(SeedData.MAX_TEST_TWO) },
            onRun = { nav.runRoutine(it.id) },
            onEdit = { r ->
                if (r.isPreset) {
                    scope.launch {
                        val name = context.getString(R.string.copy_name, context.routineTitleOf(r))
                        val desc = presetDescRes(r.presetKey)?.let { context.getString(it) } ?: r.description
                        container.repo.duplicateRoutine(r.id, name, desc)?.let { nav.editRoutine(it) }
                    }
                } else {
                    nav.editRoutine(r.id)
                }
            },
            onNew = { nav.newRoutine() },
            onOpenRewards = nav.openRewards,
        ),
        gamification = gamification,
        newBadges = unseen.size,
    )
}

/** A line under the title that changes every day. */
private val taglines = listOf(
    R.string.tagline_1,
    R.string.tagline_2,
    R.string.tagline_3,
    R.string.tagline_4,
    R.string.tagline_5,
    R.string.tagline_6,
    R.string.tagline_7,
    R.string.tagline_8,
    R.string.tagline_9,
    R.string.tagline_10,
)

private fun localDay(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

@Composable
fun TrainContent(
    profileName: String?,
    rows: List<StrengthRow>,
    summaries: List<RoutineSummary>,
    link: LinkState,
    actions: TrainActions,
    nowMs: Long = System.currentTimeMillis(),
    gamification: Gamification? = null,
    newBadges: Int = 0,
) {
    val presets = summaries.filter { it.routine.isPreset }
        .sortedBy { SeedData.presetOrder.indexOf(it.routine.presetKey).let { i -> if (i < 0) 99 else i } }
    val custom = summaries.filter { !it.routine.isPreset }.sortedBy { it.routine.name.lowercase() }
    ScreenScaffold(title = stringResource(R.string.tab_train)) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "tagline") {
                Text(
                    stringResource(taglines[Math.floorMod(localDay(nowMs), taglines.size.toLong()).toInt()]),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { ConnectionBanner(link, showSearching = false) }
            if (gamification != null) {
                item(key = "streak") { StreakCard(gamification, newBadges, actions.onOpenRewards) }
            }
            item {
                StrengthPanel(
                    rows = rows,
                    profileName = profileName,
                    nowMs = nowMs,
                    onTestGrip = actions.onTestGrip,
                    onTestAll = actions.onTestAll,
                    onTestTwoFingers = if (rows.any { it.grip.fingers <= 2 }) actions.onTestTwoFingers else null,
                )
            }
            item { SectionHeader(stringResource(R.string.builtin_routines)) }
            item {
                Text(
                    stringResource(R.string.builtin_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(presets, key = { it.routine.id }) { s -> RoutineCard(s, actions) }
            item {
                SectionHeader(stringResource(R.string.my_routines)) {
                    TextButton(onClick = actions.onNew) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text(stringResource(R.string.action_new))
                    }
                }
            }
            if (custom.isEmpty()) item { EmptyNote(stringResource(R.string.my_routines_empty)) }
            items(custom, key = { it.routine.id }) { s -> RoutineCard(s, actions) }
        }
    }
}

@Composable
private fun RoutineCard(s: RoutineSummary, actions: TrainActions) {
    val r = s.routine
    Panel(onClick = { actions.onRun(r) }, contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(routineTitle(r), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val desc = routineDescription(r)
                if (desc.isNotBlank()) {
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Pill(stringResource(R.string.minutes_short, s.minutes), MaterialTheme.colorScheme.onSurfaceVariant)
                    // How hard it is: red all-out, amber heavy, green moderate, grey warm-up.
                    val intensityColor = when {
                        s.maxEffort -> AppTheme.colors.bad
                        s.warmup -> AppTheme.colors.idle
                        s.highPct >= 80 -> AppTheme.colors.warn
                        else -> AppTheme.colors.good
                    }
                    Pill(
                        when {
                            s.maxEffort -> stringResource(R.string.intensity_max)
                            s.pulls == 0 -> "–"
                            else -> stringResource(R.string.pct_range, fmt(s.lowPct, 0), fmt(s.highPct, 0))
                        },
                        intensityColor,
                    )
                    Pill(stringResource(R.string.pulls_count, s.pulls), MaterialTheme.colorScheme.onSurfaceVariant)
                    if (s.intermittent) Pill(stringResource(R.string.repeaters), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledIconButton(onClick = { actions.onRun(r) }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.action_start), modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = { actions.onEdit(r) }) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = stringResource(if (r.isPreset) R.string.action_customize else R.string.action_edit),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Rounds to the nearest 0.5 kg for display/speech. */
fun roundHalf(kg: Double): Double = (kg * 2).roundToInt() / 2.0

package com.chindec.trainer.ui.train

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.toSpec
import com.chindec.trainer.domain.ForceAnalysis
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HoldAccuracy
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.MaxTestProtocol
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.ReportPull
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SessionRewards
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StepSpec
import com.chindec.trainer.domain.WarmupProtocol
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.gripNameOf
import com.chindec.trainer.ui.components.presetDescRes
import com.chindec.trainer.ui.components.routineTitleOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class RunPhase { SETUP, COUNTDOWN, RAMP, HOLD, REST, DONE }

data class RepResult(
    val rep: PlannedRep,
    val peakKg: Double,
    val avgKg: Double,
    val timeInZonePct: Double?,
    val samples: List<ForceSample>,
    val holdStartMs: Long,
    val holdEndMs: Long,
    val skipped: Boolean,
) {
    /** A max-effort pull that beat the max it was compared with. */
    val newBest: Boolean
        get() = rep.isMaxEffort && !skipped && peakKg > 0.0 && (rep.maxKg == null || peakKg > rep.maxKg)

    /** Saving keeps it: really pulled, with force recorded. */
    val kept: Boolean get() = !skipped && samples.isNotEmpty() && peakKg >= RunnerViewModel.MIN_SAVE_KG

    /** Seconds from the first to the last reading (what a saved pull stores). */
    val durationSec: Double get() = if (samples.size < 2) 0.0 else (samples.last().tMs - samples.first().tMs) / 1000.0

    /** The force as a saved pull keeps it. */
    val trace: List<Double> by lazy { RunnerViewModel.downsample(samples) }

    /** How closely the hold matched the target, read from [trace] as a saved pull is. */
    val accuracy: HoldAccuracy? by lazy {
        if (skipped) null else HoldAccuracy.of(trace, SessionAnalysis.traceStep(durationSec, trace.size), rep.holdSec, rep.targetMidKg, avgKg)
    }

    /** This pull for the session report, as it will be saved. */
    fun toReportPull(): ReportPull {
        val dur = durationSec
        return ReportPull(
            gripId = rep.gripId,
            gripName = rep.gripName,
            hand = rep.hand,
            setType = rep.setType,
            setNumber = rep.setNumber,
            timestamp = samples.firstOrNull()?.tMs ?: holdStartMs,
            peakKg = peakKg,
            avgKg = avgKg,
            durationSec = dur,
            targetLowKg = rep.targetLowKg,
            targetHighKg = rep.targetHighKg,
            maxKg = rep.maxKg,
            timeInZonePct = timeInZonePct,
            trace = trace,
            traceStepSec = SessionAnalysis.traceStep(dur, trace.size),
            holdSec = rep.holdSec,
            accuracy = accuracy,
        )
    }
}

data class GripMissing(val gripId: Long, val gripName: String, val hands: List<Hand>)

data class RunnerState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val title: String = "",
    val description: String = "",
    val reps: List<PlannedRep> = emptyList(),
    val index: Int = 0,
    val phase: RunPhase = RunPhase.SETUP,
    val phaseTotalMs: Long = 0L,
    val phaseRemainingMs: Long = 0L,
    val paused: Boolean = false,
    val results: List<RepResult> = emptyList(),
    val repPeakKg: Double = 0.0,
    val missingMax: List<GripMissing> = emptyList(),
    val estimatedSec: Int = 0,
    val loadFactor: Double = 1.0,
    val bodyWeightKg: Double = 0.0,
    val profileName: String = "",
    val elapsedSec: Int = 0,
    val saving: Boolean = false,
    val finished: Boolean = false,
    /** The built-in specific warm-up can be added (the routine has no warm-up of its own). */
    val warmupAvailable: Boolean = false,
    val includeWarmup: Boolean = false,
    val warmupPulls: Int = 0,
    val warmupSec: Int = 0,
    /** Grips of this session the user pulled hard on in the last 30 min: left out of the warm-up. */
    val warmGrips: Int = 0,
    /** Every grip is warm: the warm-up starts switched off and, switched on, covers them all again. */
    val allWarm: Boolean = false,
    /** What saving earned (streak, badges, records), shown before closing. */
    val rewards: SessionRewards? = null,
    /** The stored routine being run (null for a quick max test). */
    val routineId: Long? = null,
    /** The user's saved sessions, loaded when this one ends: what the summary compares it with. */
    val past: List<PastSession>? = null,
) {
    val current: PlannedRep? get() = reps.getOrNull(index)
    val next: PlannedRep? get() = reps.getOrNull(index + 1)
    /** A max test (its warm-up aside). */
    val isTestOnly: Boolean get() = reps.any { it.isMaxEffort } && reps.all { it.isMaxEffort || it.setType == SetType.WARMUP }
    val lastResult: RepResult? get() = results.lastOrNull()
    val running: Boolean get() = phase == RunPhase.COUNTDOWN || phase == RunPhase.RAMP || phase == RunPhase.HOLD || phase == RunPhase.REST

    /** Best max-effort pull of this session for a grip/hand. */
    fun sessionBest(gripId: Long, hand: Hand): Double? =
        results.filter { !it.skipped && it.rep.isMaxEffort && it.rep.gripId == gripId && it.rep.hand == hand && it.peakKg > 0 }
            .maxOfOrNull { it.peakKg }
}

/**
 * Guided session: countdown → ramp → hold → rest for every planned rep, with live force, target
 * zone, audio/haptic/voice cues and a summary to save. [testGripId] runs the quick max test of a
 * single grip instead of a stored routine.
 */
class RunnerViewModel(
    private val c: AppContainer,
    private val routineId: Long?,
    private val testGripId: Long?,
) : ViewModel() {
    private val _state = MutableStateFlow(RunnerState())
    val state: StateFlow<RunnerState> = _state.asStateFlow()

    private var routine: RoutineEntity? = null
    /** The routine's own steps; the warm-up is added in front when switched on. */
    private var baseSpecs: List<StepSpec> = emptyList()
    /** Warm-up for every grip of the session, and what the switch adds: the grips not warm yet. */
    private var fullWarmup: List<StepSpec> = emptyList()
    private var warmupSpecs: List<StepSpec> = emptyList()
    /** The user [warmupSpecs] was planned for. */
    private var warmupProfileId: Long? = null
    private var ticker: Job? = null
    private var phaseStartMs = 0L
    private var pausedAtMs = 0L
    private var holdStartMs = 0L
    private var lastBeepSec = -1
    private var spokeTenSec = false
    private var announcedIndex = -1
    private var startedAtWall = 0L
    private var startedAtElapsed = 0L
    private val buffer = ArrayList<ForceSample>()

    init {
        c.cues.prepareVoice()
        viewModelScope.launch { load() }
        viewModelScope.launch { c.force.samples.collect { onSample(it) } }
        viewModelScope.launch {
            // While setting up, follow the selected user (name, body weight) and their maxes:
            // switching user re-scales the plan even when both have the same (or no) maxes.
            combine(c.activeProfile, c.baselines) { p, b -> p to b }.collect { (p, _) ->
                if (_state.value.phase == RunPhase.SETUP && baseSpecs.isNotEmpty()) {
                    if (p?.id != warmupProfileId) planWarmup()
                    replan()
                }
            }
        }
    }

    // getString(id, *args) always runs String.format, even with no args, so a literal "%" in a
    // description ("85–90% of max") would throw. Only format when there is something to format.
    private fun str(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) c.app.getString(id) else c.app.getString(id, *args)

    private suspend fun load() {
        val grips = c.repo.allGrips().associateBy { it.id }
        if (testGripId != null) {
            val g = grips[testGripId]
            if (g == null) {
                _state.update { it.copy(loading = false, notFound = true) }
                return
            }
            val name = c.app.gripNameOf(g)
            baseSpecs = listOf(MaxTestProtocol.step(g.id, name))
            _state.update { it.copy(loading = false, title = str(R.string.max_test_title, name), description = str(R.string.max_test_desc)) }
        } else {
            val r = routineId?.let { c.repo.routine(it) }
            if (r == null) {
                _state.update { it.copy(loading = false, notFound = true) }
                return
            }
            routine = r
            // Built-in routines skip grips switched off in Settings; custom ones keep what the user chose.
            baseSpecs = c.repo.steps(r.id).mapNotNull { s ->
                grips[s.gripId]?.takeIf { !r.isPreset || !it.archived }?.let { g -> s.toSpec(c.app.gripNameOf(g)) }
            }
            val desc = presetDescRes(r.presetKey)?.let { str(it) } ?: r.description
            _state.update { it.copy(loading = false, title = c.app.routineTitleOf(r), description = desc, routineId = r.id) }
        }
        val canWarmUp = baseSpecs.isNotEmpty() && baseSpecs.none { it.setType == SetType.WARMUP }
        fullWarmup = if (canWarmUp) WarmupProtocol.steps(baseSpecs) { id -> grips[id]?.fingers } else emptyList()
        _state.update { it.copy(warmupAvailable = canWarmUp) }
        planWarmup()
        replan()
    }

    /**
     * What the warm-up switch adds for the selected user, and whether it starts on: grips they
     * pulled hard on in the last 30 min are left out; with every grip warm it starts off.
     */
    private fun planWarmup() {
        val profileId = c.activeProfile.value?.id
        warmupProfileId = profileId
        if (fullWarmup.isEmpty()) return
        val warm = c.warmGrips.warm(profileId, now())
        val cold = fullWarmup.filter { it.gripId !in warm }
        warmupSpecs = cold.ifEmpty { fullWarmup }
        val warmupReps = RoutinePlanner.build(warmupSpecs, emptyMap())
        _state.update {
            it.copy(
                includeWarmup = cold.isNotEmpty() && WarmupProtocol.recommended(baseSpecs),
                warmupPulls = warmupReps.size,
                warmupSec = RoutinePlanner.estimateDurationSec(warmupReps, countdownSec()) + WarmupProtocol.TRANSITION_SEC,
                warmGrips = fullWarmup.size - cold.size,
                allWarm = cold.isEmpty(),
            )
        }
    }

    private fun replan() {
        val s = c.settings.settings.value
        val profile = c.activeProfile.value
        val specs = if (_state.value.includeWarmup) warmupSpecs + baseSpecs else baseSpecs
        val reps = WarmupProtocol.withTransition(RoutinePlanner.build(specs, c.baselines.value.maxes, _state.value.loadFactor, s.extraWeakSet))
        // Grips whose work has nothing to scale to (warm-up pulls fall back to % effort and don't count).
        val missing = reps.filter { !it.isMaxEffort && it.setType != SetType.WARMUP && it.maxKg == null }
            .groupBy { it.gripId }
            .map { (gid, list) -> GripMissing(gid, list.first().gripName, list.map { it.hand }.distinct().sortedBy { it.ordinal }) }
        _state.update {
            it.copy(
                reps = reps,
                missingMax = missing,
                estimatedSec = RoutinePlanner.estimateDurationSec(reps, countdownSec()),
                bodyWeightKg = profile?.bodyWeightKg ?: 0.0,
                profileName = profile?.name ?: "",
            )
        }
    }

    fun setWarmup(on: Boolean) {
        val st = _state.value
        if (st.phase != RunPhase.SETUP || !st.warmupAvailable || st.includeWarmup == on) return
        _state.update { it.copy(includeWarmup = on) }
        replan()
    }

    fun setLoadFactor(f: Double) {
        if (_state.value.phase != RunPhase.SETUP) return
        _state.update { it.copy(loadFactor = f) }
        replan()
    }

    private fun countdownSec(): Int = c.settings.settings.value.countdownSec.coerceIn(3, 15)
    private fun now(): Long = SystemClock.elapsedRealtime()

    fun start() {
        val st = _state.value
        if (st.reps.isEmpty() || st.phase != RunPhase.SETUP) return
        startedAtWall = System.currentTimeMillis()
        startedAtElapsed = now()
        announcedIndex = -1
        _state.update { it.copy(results = emptyList(), elapsedSec = 0) }
        beginRep(0, withCountdown = true)
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    private fun enterPhase(phase: RunPhase, durationMs: Long) {
        phaseStartMs = now()
        lastBeepSec = -1
        spokeTenSec = false
        _state.update { it.copy(phase = phase, phaseTotalMs = durationMs, phaseRemainingMs = durationMs) }
    }

    private fun beginRep(index: Int, withCountdown: Boolean) {
        val rep = _state.value.reps.getOrNull(index) ?: return finishSession()
        _state.update { it.copy(index = index, repPeakKg = 0.0) }
        buffer.clear()
        if (withCountdown) {
            enterPhase(RunPhase.COUNTDOWN, countdownSec() * 1000L)
            if (announcedIndex != index) {
                announcedIndex = index
                c.cues.speak(announcement(rep))
            }
        } else {
            startRamp(rep)
        }
    }

    private fun startRamp(rep: PlannedRep) {
        buffer.clear()
        _state.update { it.copy(repPeakKg = 0.0) }
        enterPhase(RunPhase.RAMP, (rep.rampSec * 1000).toLong())
        c.cues.rampStart()
    }

    private fun tick() {
        val st = _state.value
        if (st.paused || !st.running) return
        val elapsed = now() - phaseStartMs
        val remaining = (st.phaseTotalMs - elapsed).coerceAtLeast(0L)
        val total = ((now() - startedAtElapsed) / 1000).toInt()
        _state.update { it.copy(phaseRemainingMs = remaining, elapsedSec = total) }
        val secLeft = ceil(remaining / 1000.0).toInt()
        when (st.phase) {
            RunPhase.COUNTDOWN -> if (secLeft in 1..3 && secLeft != lastBeepSec) {
                lastBeepSec = secLeft
                c.cues.countdownTick()
            }
            RunPhase.HOLD -> if (st.phaseTotalMs >= 5_000L && secLeft in 1..3 && secLeft != lastBeepSec) {
                lastBeepSec = secLeft
                c.cues.holdTick()
            }
            RunPhase.REST -> {
                val next = st.next
                if (next != null && !next.firstInSet && secLeft in 1..3 && secLeft != lastBeepSec) {
                    lastBeepSec = secLeft
                    c.cues.countdownTick()
                }
                if (!spokeTenSec && st.phaseTotalMs >= 25_000L && remaining in 1L..10_000L) {
                    spokeTenSec = true
                    c.cues.speak(str(R.string.tts_ten_seconds))
                }
            }
            else -> Unit
        }
        if (remaining <= 0L) advance()
    }

    private fun advance() {
        val st = _state.value
        val rep = st.current ?: return finishSession()
        when (st.phase) {
            RunPhase.COUNTDOWN -> startRamp(rep)
            RunPhase.RAMP -> {
                holdStartMs = now()
                enterPhase(RunPhase.HOLD, (rep.holdSec * 1000).toLong())
                c.cues.holdStart()
            }
            RunPhase.HOLD -> {
                c.cues.holdEnd()
                finishRep(skipped = false)
            }
            RunPhase.REST -> nextRep()
            else -> Unit
        }
    }

    private fun finishRep(skipped: Boolean) {
        val st = _state.value
        val rep = st.current ?: return
        val end = now()
        if (!skipped && WarmupProtocol.warms(rep)) c.activeProfile.value?.let { c.warmGrips.mark(it.id, rep.gripId, end) }
        val samples = buffer.toList()
        buffer.clear()
        val metrics = if (skipped || samples.isEmpty()) null else ForceAnalysis.analyzeWindow(samples, holdStartMs, end)
        val tiz = if (metrics != null && rep.targetLowKg != null && rep.targetHighKg != null) {
            ForceAnalysis.timeInZonePct(samples, holdStartMs, end, rep.targetLowKg, rep.targetHighKg)
        } else {
            null
        }
        val result = RepResult(rep, metrics?.peakKg ?: 0.0, metrics?.avgKg ?: 0.0, tiz, samples, holdStartMs, end, skipped || metrics == null)
        _state.update { it.copy(results = it.results + result) }
        val next = st.next
        if (next == null) {
            finishSession()
            return
        }
        val parts = ArrayList<String>()
        if (rep.isMaxEffort && !result.skipped) {
            parts += str(R.string.tts_peak, fmt(result.peakKg, 1))
            if (result.newBest) parts += str(R.string.tts_new_best)
        }
        // The same set with the other hand: the switch between the two hands of a set.
        val otherHand = next.stepIndex == rep.stepIndex && next.setNumber == rep.setNumber && next.hand != rep.hand
        if (rep.restAfterSec <= 0) {
            // No rest (the other hand right after this one): straight to its countdown, with one
            // utterance, since a later one would cut this one short.
            if (next.firstInSet) {
                parts += announcement(next, withGrip = !otherHand || next.gripId != rep.gripId)
                announcedIndex = next.index
            }
            if (parts.isNotEmpty()) c.cues.speak(parts.joinToString(". "))
            nextRep()
            return
        }
        enterPhase(RunPhase.REST, rep.restAfterSec * 1000L)
        if (rep.restAfterSec >= SPEAK_REST_MIN_SEC) {
            // How each hand of the set just done held its target: heard without looking.
            setResults(_state.value.results, result).forEach { r -> r.accuracy?.let { parts += accuracyCue(r.rep.hand, it) } }
            parts += str(if (otherHand && next.gripId == rep.gripId) R.string.tts_switch_hands else R.string.tts_rest)
            parts += announcement(next)
            announcedIndex = next.index
        }
        if (parts.isNotEmpty()) c.cues.speak(parts.joinToString(". "))
    }

    private fun nextRep() {
        val st = _state.value
        val next = st.next ?: return finishSession()
        beginRep(next.index, withCountdown = next.firstInSet)
    }

    private fun finishSession() {
        ticker?.cancel()
        ticker = null
        if (_state.value.phase == RunPhase.DONE) return
        buffer.clear()
        _state.update { it.copy(phase = RunPhase.DONE, paused = false, phaseRemainingMs = 0L) }
        c.cues.restDone()
        c.cues.speak(str(DONE_LINES[((startedAtWall / 1000) % DONE_LINES.size).toInt()]))
        loadPast()
    }

    /** The user's saved sessions, for the summary to compare this one with (none if they can't be read). */
    private fun loadPast() {
        val profileId = c.activeProfile.value?.id
        viewModelScope.launch {
            val past = if (profileId == null) {
                emptyList()
            } else {
                runCatching { withContext(Dispatchers.Default) { c.repo.pastSessions(profileId) } }.getOrDefault(emptyList())
            }
            _state.update { it.copy(past = past) }
        }
    }

    /** "Left hand, 94 percent accuracy, under target." */
    private fun accuracyCue(hand: Hand, a: HoldAccuracy): String {
        val text = str(R.string.tts_accuracy, str(if (hand == Hand.LEFT) R.string.tts_left_hand else R.string.tts_right_hand), a.accuracyPct.roundToInt())
        return when {
            !a.off -> text
            a.biasKg > 0 -> text + ", " + str(R.string.tts_over)
            else -> text + ", " + str(R.string.tts_under)
        }
    }

    /**
     * "Left hand. Half crimp. 39 kilos" (or "max effort" / "% effort" when no max is known);
     * without the grip when it doesn't change.
     */
    private fun announcement(rep: PlannedRep, withGrip: Boolean = true): String {
        val hand = str(if (rep.hand == Hand.LEFT) R.string.tts_left_hand else R.string.tts_right_hand)
        val mid = rep.targetMidKg?.let { roundHalf(it) }
        val target = when {
            rep.isMaxEffort -> str(R.string.tts_max_effort)
            mid != null -> str(R.string.tts_kilos, fmt(mid, if (mid % 1.0 == 0.0) 0 else 1))
            else -> str(R.string.tts_pct_effort, ((rep.pctLow + rep.pctHigh) / 2).roundToInt())
        }
        return if (withGrip) "$hand. ${rep.gripName}. $target" else "$hand. $target"
    }

    private fun onSample(s: ForceSample) {
        val st = _state.value
        if (st.paused) return
        if (st.phase == RunPhase.RAMP || st.phase == RunPhase.HOLD) {
            buffer.add(s)
            if (s.kg > st.repPeakKg) _state.update { it.copy(repPeakKg = s.kg) }
        }
    }

    fun pause() {
        val st = _state.value
        if (!st.running || st.paused) return
        pausedAtMs = now()
        c.cues.stopVoice()
        if (st.phase == RunPhase.RAMP || st.phase == RunPhase.HOLD) {
            // An interrupted pull is repeated from its countdown.
            buffer.clear()
            phaseStartMs = now()
            lastBeepSec = -1
            val ms = countdownSec() * 1000L
            _state.update { it.copy(phase = RunPhase.COUNTDOWN, phaseTotalMs = ms, phaseRemainingMs = ms, repPeakKg = 0.0, paused = true) }
        } else {
            _state.update { it.copy(paused = true) }
        }
    }

    fun resume() {
        if (!_state.value.paused) return
        phaseStartMs += now() - pausedAtMs
        _state.update { it.copy(paused = false) }
    }

    /** Skips the current pull (or the rest of the current rest period). */
    fun skip() {
        val st = _state.value
        if (!st.running) return
        if (st.paused) resume()
        when (st.phase) {
            RunPhase.COUNTDOWN, RunPhase.RAMP, RunPhase.HOLD -> {
                c.cues.stopVoice()
                finishRep(skipped = true)
            }
            RunPhase.REST -> nextRep()
            else -> Unit
        }
    }

    fun finishEarly() {
        if (_state.value.running) finishSession()
    }

    fun save(freshness: Freshness?, pain: PainStatus?, notes: String) {
        val st = _state.value
        if (st.saving || st.finished || st.rewards != null) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val profile = c.activeProfile.value
            val kept = st.results.filter { it.kept }
            val earned: SessionRewards? = if (profile != null && kept.isNotEmpty()) {
                // Streak, badges and records before this session, to tell what it earned.
                val before = runCatching { c.rewards.snapshot(profile.id) }.getOrNull()
                val grips = c.repo.allGrips().associateBy { it.id }
                val session = SessionEntity(
                    profileId = profile.id,
                    profileName = profile.name,
                    type = (if (st.isTestOnly) SessionType.TEST else SessionType.ROUTINE).name,
                    routineId = routine?.id,
                    routineName = routine?.name,
                    startedAt = startedAtWall,
                    endedAt = System.currentTimeMillis(),
                    bodyWeightKg = profile.bodyWeightKg,
                    freshness = freshness?.name,
                    painStatus = pain?.name,
                    notes = notes.trim(),
                    loadFactor = st.loadFactor,
                )
                val pulls = kept.map { r ->
                    val first = r.samples.first().tMs
                    val last = r.samples.last().tMs
                    val durSec = (last - first) / 1000.0
                    PullEntity(
                        sessionId = 0,
                        gripId = r.rep.gripId,
                        gripName = grips[r.rep.gripId]?.name ?: r.rep.gripName,
                        hand = r.rep.hand.code,
                        setType = r.rep.setType.name,
                        setIndex = r.rep.setNumber,
                        timestamp = startedAtWall + (first - startedAtElapsed),
                        peakKg = r.peakKg,
                        avgKg = r.avgKg,
                        durationSec = durSec,
                        rampSec = r.rep.rampSec,
                        holdSec = r.rep.holdSec,
                        targetKg = r.rep.targetMidKg,
                        targetPctLow = if (r.rep.isMaxEffort) null else r.rep.pctLow,
                        targetPctHigh = if (r.rep.isMaxEffort) null else r.rep.pctHigh,
                        timeInZonePct = r.timeInZonePct,
                        sampleCount = r.samples.size,
                        sampleRateHz = if (durSec > 0) (r.samples.size - 1) / durSec else 0.0,
                        traceSummary = traceSummary(r.samples),
                    )
                }
                c.repo.saveSession(session, pulls)
                before?.let { b -> runCatching { c.rewards.afterSave(profile.id, b) }.getOrNull() }
            } else {
                null
            }
            val shown = earned?.takeIf { it.worthShowing }?.let { r ->
                // Offer reminders once, with the first rewards, when notifications are off.
                val s = c.settings.current()
                val ask = !c.notificationsAllowed.value && (s.streakReminders || s.rewardNotifications) && !s.askedNotifications
                if (ask) c.settings.update { it.copy(askedNotifications = true) }
                r.copy(askReminders = ask)
            }
            _state.update { if (shown != null) it.copy(saving = false, rewards = shown) else it.copy(saving = false, finished = true) }
        }
    }

    /** Leaves the rewards screen: the session is saved, so this closes the runner. */
    fun closeRewards() {
        _state.update { it.copy(finished = true) }
    }

    fun useLook(look: Look) {
        val id = c.activeProfile.value?.id ?: return
        viewModelScope.launch { c.rewards.setLook(id, look) }
    }

    fun discard() {
        ticker?.cancel()
        c.cues.stopVoice()
        _state.update { it.copy(finished = true) }
    }

    override fun onCleared() {
        ticker?.cancel()
        c.cues.stopVoice()
    }

    companion object {
        private const val TICK_MS = 50L
        private const val SPEAK_REST_MIN_SEC = 8
        const val MIN_SAVE_KG = 1.0

        private const val TRACE_STEP_MS = 100L

        /** What the voice says at the end, one of them each time. */
        private val DONE_LINES = listOf(R.string.tts_done, R.string.tts_done_2, R.string.tts_done_3, R.string.tts_done_4)

        /**
         * Each hand's latest pull of the set [last] belongs to (both hands when they pulled back to
         * back), in the order they were pulled.
         */
        fun setResults(results: List<RepResult>, last: RepResult): List<RepResult> =
            results.filter { it.rep.stepIndex == last.rep.stepIndex && it.rep.setNumber == last.rep.setNumber }
                .groupBy { it.rep.hand }.values.map { it.last() }.sortedBy { it.rep.index }

        /**
         * The force every 0.1 s from the first reading, each point the reading nearest to it: what a
         * saved pull keeps of its trace. A fixed grid, so the points keep their time even when the
         * scale's readings come unevenly (or a few go missing).
         */
        fun downsample(samples: List<ForceSample>): List<Double> {
            if (samples.isEmpty()) return emptyList()
            val t0 = samples.first().tMs
            val span = samples.last().tMs - t0
            if (span <= 0) return listOf(samples.first().kg)
            val out = ArrayList<Double>((span / TRACE_STEP_MS + 1).toInt())
            var i = 0
            var t = t0
            while (t <= t0 + span) {
                while (i + 1 < samples.size && samples[i + 1].tMs <= t) i++
                val a = samples[i]
                val b = samples.getOrNull(i + 1)
                out += if (b != null && b.tMs - t < t - a.tMs) b.kg else a.kg
                t += TRACE_STEP_MS
            }
            return out
        }

        /** Force trace downsampled to ~10 Hz, "kg;kg;…". */
        fun traceSummary(samples: List<ForceSample>): String? {
            if (samples.isEmpty()) return null
            return downsample(samples).joinToString(";") { String.format(java.util.Locale.US, "%.2f", it) }
        }
    }
}

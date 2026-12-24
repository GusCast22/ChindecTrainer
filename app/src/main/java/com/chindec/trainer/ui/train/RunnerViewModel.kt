package com.chindec.trainer.ui.train

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.domain.AsymmetryResult
import com.chindec.trainer.domain.ForceAnalysis
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StepSpec
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.test.TestViewModel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

enum class Phase(val label: String) {
    SETUP("Setup"),
    COUNTDOWN("Get ready"),
    RAMP("Ramp up smoothly"),
    HOLD("HOLD"),
    REST("Rest"),
    DONE("Done"),
}

data class RepResult(val rep: PlannedRep, val peakKg: Double?, val avgKg: Double?, val inZonePct: Double?)

data class BaselineRow(val gripId: Long, val gripName: String, val left: Double?, val right: Double?, val asym: AsymmetryResult?)

data class RunnerState(
    val loading: Boolean = true,
    val routineName: String = "",
    val specs: List<StepSpec> = emptyList(),
    val baselines: List<BaselineRow> = emptyList(),
    val profile: ProfileEntity? = null,
    val pain: PainStatus? = null,
    val reduceLoad: Boolean = false,
    val extraWeakSet: Boolean = true,
    val phase: Phase = Phase.SETUP,
    val reps: List<PlannedRep> = emptyList(),
    val index: Int = 0,
    val remainingMs: Long = 0L,
    val phaseTotalMs: Long = 0L,
    val paused: Boolean = false,
    val results: List<RepResult> = emptyList(),
    val painStop: Boolean = false,
    val showFinish: Boolean = false,
    val finished: Boolean = false,
    val error: String? = null,
) {
    val current: PlannedRep? get() = reps.getOrNull(index)
    val next: PlannedRep? get() = reps.getOrNull(index + 1)
    val active: Boolean get() = phase != Phase.SETUP && phase != Phase.DONE
}

class RunnerViewModel(private val c: AppContainer, private val routineId: Long) : ViewModel() {

    private val _state = MutableStateFlow(RunnerState())
    val state: StateFlow<RunnerState> = _state.asStateFlow()

    private var maxes: Map<Pair<Long, Hand>, Double> = emptyMap()
    private var session: Deferred<Long>? = null
    private var phaseEndAt = 0L
    private var lastCueSecond = -1
    private var recording = false
    private val recorded = ArrayList<ForceSample>()
    private var holdStartAt = 0L
    private var loadFactor = 1.0

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch { c.force.samples.collect { if (recording) recorded.add(it) } }
        viewModelScope.launch {
            while (isActive) {
                delay(50)
                tick()
            }
        }
    }

    private suspend fun load() {
        val routine = c.repo.routine(routineId)
        if (routine == null) {
            _state.update { it.copy(loading = false, error = "Routine not found") }
            return
        }
        val grips = c.repo.allGrips().associateBy { it.id }
        val steps = c.repo.steps(routineId)
        val settings = c.settings.settings.value
        val profiles = c.repo.observeProfiles().first()
        val profile = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
        maxes = if (profile != null) c.repo.latestBaselines(profile.id) else emptyMap()
        val specs = steps.map { s ->
            StepSpec(
                gripId = s.gripId,
                gripName = grips[s.gripId]?.name ?: "Grip #${s.gripId}",
                setType = enumOrNull<SetType>(s.setType) ?: SetType.WORK,
                sets = s.sets,
                targetPctLow = s.targetPctLow,
                targetPctHigh = s.targetPctHigh,
                progressionPct = RoutinePlanner.parseProgression(s.progressionPct),
                manualMaxKg = s.manualMaxKg,
                rampSec = s.rampSec,
                holdSec = s.holdSec,
                restSec = s.restSec,
                switchSec = s.switchSec,
                handSequence = enumOrNull<HandSequence>(s.handSequence) ?: HandSequence.WEAKER_FIRST,
            )
        }
        val baselines = specs.map { it.gripId }.distinct().map { gid ->
            val l = maxes[gid to Hand.LEFT]
            val r = maxes[gid to Hand.RIGHT]
            BaselineRow(gid, grips[gid]?.name ?: "Grip #$gid", l, r, if (l != null && r != null) StrengthMath.asymmetry(l, r) else null)
        }
        _state.update {
            it.copy(
                loading = false,
                routineName = routine.name,
                specs = specs,
                baselines = baselines,
                profile = profile,
                extraWeakSet = settings.extraWeakSet,
            )
        }
    }

    fun setPain(p: PainStatus?) = _state.update { it.copy(pain = p, reduceLoad = if (p == PainStatus.AMBER) true else it.reduceLoad) }
    fun setReduceLoad(v: Boolean) = _state.update { it.copy(reduceLoad = v) }
    fun setExtraWeakSet(v: Boolean) = _state.update { it.copy(extraWeakSet = v) }

    fun start() {
        val st = _state.value
        if (st.pain == PainStatus.RED || st.active) return
        val profile = st.profile ?: run {
            _state.update { it.copy(error = "Create a profile first (Settings)") }
            return
        }
        loadFactor = if (st.reduceLoad) 0.75 else 1.0
        val reps = RoutinePlanner.build(st.specs, maxes, loadFactor, st.extraWeakSet)
        if (reps.isEmpty()) {
            _state.update { it.copy(error = "This routine has no steps") }
            return
        }
        session = viewModelScope.async {
            c.repo.createSession(
                SessionEntity(
                    profileId = profile.id,
                    profileName = profile.name,
                    type = SessionType.ROUTINE.name,
                    routineId = routineId,
                    routineName = st.routineName,
                    bodyWeightKg = profile.bodyWeightKg,
                    painStatus = st.pain?.name,
                    loadFactor = loadFactor,
                ),
            )
        }
        _state.update { it.copy(reps = reps, index = 0, results = emptyList(), error = null) }
        enterPhase(Phase.COUNTDOWN, countdownMs())
    }

    private fun countdownMs(): Long = c.settings.settings.value.countdownSec.coerceIn(1, 10) * 1000L

    private fun enterPhase(phase: Phase, durationMs: Long) {
        phaseEndAt = SystemClock.elapsedRealtime() + durationMs
        lastCueSecond = -1
        _state.update { it.copy(phase = phase, remainingMs = durationMs, phaseTotalMs = durationMs) }
    }

    private fun tick() {
        val st = _state.value
        if (!st.active || st.paused) return
        val now = SystemClock.elapsedRealtime()
        val remaining = phaseEndAt - now
        val secLeft = ceil(remaining / 1000.0).toInt()
        if (secLeft != lastCueSecond) {
            when (st.phase) {
                Phase.COUNTDOWN -> if (secLeft in 1..10) c.cues.countdownTick()
                Phase.HOLD -> if (secLeft in 1..3) c.cues.holdTick()
                else -> {}
            }
            lastCueSecond = secLeft
        }
        if (remaining <= 0) advance(now) else _state.update { it.copy(remainingMs = remaining) }
    }

    private fun advance(now: Long) {
        val st = _state.value
        val rep = st.current ?: return
        when (st.phase) {
            Phase.COUNTDOWN -> {
                recorded.clear()
                recording = true
                if (rep.rampSec > 0.0) {
                    c.cues.rampStart()
                    enterPhase(Phase.RAMP, (rep.rampSec * 1000).toLong())
                } else {
                    startHold(rep, now)
                }
            }
            Phase.RAMP -> startHold(rep, now)
            Phase.HOLD -> {
                recording = false
                c.cues.holdEnd()
                saveRep(rep, recorded.toList(), holdStartAt, now)
                restOrDone(rep)
            }
            Phase.REST -> {
                c.cues.restDone()
                _state.update { it.copy(index = it.index + 1) }
                enterPhase(Phase.COUNTDOWN, countdownMs())
            }
            else -> {}
        }
    }

    private fun startHold(rep: PlannedRep, now: Long) {
        holdStartAt = now
        c.cues.holdStart()
        enterPhase(Phase.HOLD, (rep.holdSec * 1000).toLong())
    }

    private fun restOrDone(rep: PlannedRep) {
        val st = _state.value
        if (st.index >= st.reps.lastIndex) {
            _state.update { it.copy(phase = Phase.DONE, showFinish = true) }
        } else {
            enterPhase(Phase.REST, maxOf(3, rep.restAfterSec) * 1000L)
        }
    }

    private fun saveRep(rep: PlannedRep, samples: List<ForceSample>, holdStart: Long, holdEnd: Long) {
        val metrics = ForceAnalysis.analyzeWindow(samples, holdStart + 250L, holdEnd)
        val inZone = if (rep.targetLowKg != null && rep.targetHighKg != null) {
            ForceAnalysis.timeInZonePct(samples, holdStart + 250L, holdEnd, rep.targetLowKg, rep.targetHighKg)
        } else {
            null
        }
        _state.update { it.copy(results = it.results + RepResult(rep, metrics?.peakKg, metrics?.avgKg, inZone)) }
        if (metrics == null) return
        val sessionDeferred = session ?: return
        viewModelScope.launch {
            val sid = sessionDeferred.await()
            val duration = (metrics.pullEndMs - metrics.pullStartMs) / 1000.0
            c.repo.addPull(
                PullEntity(
                    sessionId = sid,
                    gripId = rep.gripId,
                    gripName = rep.gripName,
                    hand = rep.hand.code,
                    setType = rep.setType.name,
                    setIndex = rep.setNumber,
                    peakKg = metrics.peakKg,
                    avgKg = metrics.avgKg,
                    durationSec = duration,
                    rampSec = rep.rampSec,
                    holdSec = rep.holdSec,
                    targetKg = rep.targetMidKg,
                    targetPctLow = rep.pctLow,
                    targetPctHigh = rep.pctHigh,
                    timeInZonePct = inZone,
                    sampleCount = metrics.sampleCount,
                    sampleRateHz = if (duration > 0) metrics.sampleCount / duration else 0.0,
                    traceSummary = TestViewModel.summarizeTrace(samples),
                ),
            )
        }
    }

    fun togglePause() {
        val st = _state.value
        if (!st.active) return
        val now = SystemClock.elapsedRealtime()
        if (st.paused) {
            phaseEndAt = now + st.remainingMs
            _state.update { it.copy(paused = false) }
        } else {
            _state.update { it.copy(paused = true, remainingMs = maxOf(0L, phaseEndAt - now)) }
        }
    }

    /** Skip the rest, or skip the current rep (not saved). */
    fun skip() {
        val st = _state.value
        when (st.phase) {
            Phase.REST -> advance(SystemClock.elapsedRealtime())
            Phase.COUNTDOWN, Phase.RAMP, Phase.HOLD -> {
                recording = false
                recorded.clear()
                if (st.index >= st.reps.lastIndex) {
                    _state.update { it.copy(phase = Phase.DONE, showFinish = true) }
                } else {
                    _state.update { it.copy(index = it.index + 1) }
                    enterPhase(Phase.COUNTDOWN, countdownMs())
                }
            }
            else -> {}
        }
    }

    fun reportPain(p: PainStatus) {
        when (p) {
            PainStatus.RED -> {
                recording = false
                c.cues.warning()
                _state.update { it.copy(pain = p, painStop = true, paused = true, remainingMs = maxOf(0L, phaseEndAt - SystemClock.elapsedRealtime())) }
            }
            PainStatus.AMBER -> {
                val st = _state.value
                val factor = if (st.reduceLoad) 1.0 else 0.75
                if (factor != 1.0) loadFactor *= factor
                _state.update { s ->
                    s.copy(
                        pain = p,
                        reduceLoad = true,
                        reps = s.reps.mapIndexed { i, r ->
                            if (i >= s.index && factor != 1.0) {
                                r.copy(targetLowKg = r.targetLowKg?.times(factor), targetHighKg = r.targetHighKg?.times(factor))
                            } else {
                                r
                            }
                        },
                    )
                }
            }
            PainStatus.GREEN -> _state.update { it.copy(pain = p) }
        }
    }

    fun requestEnd() {
        val st = _state.value
        if (st.active && !st.paused) togglePause()
        _state.update { it.copy(showFinish = true) }
    }

    fun dismissFinish() = _state.update { it.copy(showFinish = false) }

    fun finish(freshness: Freshness?, pain: PainStatus?, notes: String) {
        recording = false
        val deferred = session
        viewModelScope.launch {
            if (deferred != null) {
                val sid = deferred.await()
                if (c.repo.pulls(sid).isEmpty() && notes.isBlank()) {
                    c.repo.deleteSession(sid)
                } else {
                    c.repo.session(sid)?.let { s ->
                        c.repo.updateSession(
                            s.copy(
                                endedAt = System.currentTimeMillis(),
                                freshness = freshness?.name,
                                painStatus = pain?.name,
                                notes = notes,
                                loadFactor = loadFactor,
                            ),
                        )
                    }
                }
            }
            _state.update { it.copy(showFinish = false, finished = true, phase = Phase.DONE) }
        }
    }
}

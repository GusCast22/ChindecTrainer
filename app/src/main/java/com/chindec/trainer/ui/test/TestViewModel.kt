package com.chindec.trainer.ui.test

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.domain.AsymmetryResult
import com.chindec.trainer.domain.ForceAnalysis
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PullMetrics
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecState { IDLE, ARMED, RECORDING, RESULT }

data class GripAsymmetry(val gripName: String, val result: AsymmetryResult)

data class TestState(
    val gripId: Long? = null,
    val hand: Hand = Hand.LEFT,
    val rec: RecState = RecState.IDLE,
    val runningPeak: Double = 0.0,
    val recorded: List<ForceSample> = emptyList(),
    val result: PullMetrics? = null,
    val sessionId: Long? = null,
    val sessionPulls: List<PullEntity> = emptyList(),
    val asymmetry: List<GripAsymmetry> = emptyList(),
    val freshness: Freshness? = null,
    val showFinish: Boolean = false,
)

class TestViewModel(private val c: AppContainer) : ViewModel() {

    val grips: StateFlow<List<GripEntity>> =
        c.repo.observeGrips().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProfile: StateFlow<ProfileEntity?> =
        combine(c.repo.observeProfiles(), c.settings.settings) { list, s ->
            list.firstOrNull { it.id == s.activeProfileId } ?: list.firstOrNull()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow(TestState())
    val state: StateFlow<TestState> = _state.asStateFlow()

    private val buffer = ArrayList<ForceSample>()
    private var recordStart = 0L
    private var belowSince: Long? = null
    private var sampleTimes = ArrayList<Long>()

    init {
        viewModelScope.launch { c.force.samples.collect { onSample(it) } }
    }

    fun selectGrip(id: Long) = _state.update { it.copy(gripId = id) }
    fun selectHand(h: Hand) = _state.update { it.copy(hand = h) }
    fun setFreshness(f: Freshness?) = _state.update { it.copy(freshness = f) }
    fun tare() = c.force.tare()

    fun arm() {
        buffer.clear()
        belowSince = null
        _state.update { it.copy(rec = RecState.ARMED, result = null, recorded = emptyList(), runningPeak = 0.0) }
        c.cues.countdownTick()
    }

    fun cancel() = _state.update { it.copy(rec = RecState.IDLE, result = null, recorded = emptyList()) }

    fun stop() {
        if (_state.value.rec == RecState.RECORDING) finishPull() else cancel()
    }

    private fun onSample(s: ForceSample) {
        val st = _state.value
        val threshold = c.settings.settings.value.analysis.startThresholdKg
        when (st.rec) {
            RecState.ARMED -> if (s.kg >= threshold) {
                buffer.clear()
                buffer.add(s)
                recordStart = s.tMs
                belowSince = null
                c.cues.rampStart()
                _state.update { it.copy(rec = RecState.RECORDING, runningPeak = s.kg) }
            }
            RecState.RECORDING -> {
                buffer.add(s)
                if (s.kg < threshold) {
                    val since = belowSince ?: s.tMs.also { belowSince = it }
                    if (s.tMs - since >= 500 && s.tMs - recordStart >= 1_000) finishPull()
                } else {
                    belowSince = null
                }
                if (s.tMs - recordStart > MAX_PULL_MS) finishPull()
                if (_state.value.rec == RecState.RECORDING && s.kg > _state.value.runningPeak) {
                    _state.update { it.copy(runningPeak = s.kg) }
                }
            }
            else -> {}
        }
    }

    private fun finishPull() {
        val samples = buffer.toList()
        val metrics = ForceAnalysis.analyze(samples, c.settings.settings.value.analysis)
        c.cues.holdEnd()
        _state.update { it.copy(rec = RecState.RESULT, result = metrics, recorded = samples) }
    }

    fun discard() = _state.update { it.copy(rec = RecState.IDLE, result = null, recorded = emptyList()) }

    fun save() {
        val st = _state.value
        val metrics = st.result ?: return
        val profile = activeProfile.value ?: return
        val grip = grips.value.firstOrNull { it.id == st.gripId } ?: grips.value.firstOrNull() ?: return
        viewModelScope.launch {
            val sessionId = st.sessionId ?: c.repo.createSession(
                SessionEntity(
                    profileId = profile.id,
                    profileName = profile.name,
                    type = SessionType.TEST.name,
                    bodyWeightKg = profile.bodyWeightKg,
                    freshness = st.freshness?.name,
                ),
            )
            val setIndex = st.sessionPulls.count { it.gripId == grip.id && it.hand == st.hand.code } + 1
            val durationSec = metrics.durationSec
            c.repo.addPull(
                PullEntity(
                    sessionId = sessionId,
                    gripId = grip.id,
                    gripName = grip.name,
                    hand = st.hand.code,
                    setType = SetType.TEST.name,
                    setIndex = setIndex,
                    peakKg = metrics.peakKg,
                    avgKg = metrics.avgKg,
                    durationSec = durationSec,
                    rampSec = c.settings.settings.value.analysis.rampIgnoreSec,
                    holdSec = (metrics.windowEndMs - metrics.windowStartMs) / 1000.0,
                    sampleCount = metrics.sampleCount,
                    sampleRateHz = if (durationSec > 0) metrics.sampleCount / durationSec else 0.0,
                    traceSummary = summarizeTrace(st.recorded),
                ),
            )
            val pulls = c.repo.pulls(sessionId)
            _state.update {
                it.copy(
                    sessionId = sessionId,
                    sessionPulls = pulls,
                    asymmetry = computeAsymmetry(pulls),
                    rec = RecState.IDLE,
                    result = null,
                    recorded = emptyList(),
                    gripId = grip.id,
                    hand = it.hand.other(),
                )
            }
        }
    }

    fun requestFinish() = _state.update { it.copy(showFinish = true) }
    fun dismissFinish() = _state.update { it.copy(showFinish = false) }

    fun finishSession(freshness: Freshness?, pain: PainStatus?, notes: String) {
        val id = _state.value.sessionId
        viewModelScope.launch {
            if (id != null) {
                c.repo.session(id)?.let { s ->
                    c.repo.updateSession(
                        s.copy(endedAt = System.currentTimeMillis(), freshness = freshness?.name, painStatus = pain?.name, notes = notes),
                    )
                }
            }
            _state.update { TestState(gripId = it.gripId) }
        }
    }

    companion object {
        private const val MAX_PULL_MS = 120_000L

        fun computeAsymmetry(pulls: List<PullEntity>): List<GripAsymmetry> =
            pulls.groupBy { it.gripId }.mapNotNull { (_, list) ->
                val l = list.filter { it.hand == Hand.LEFT.code }.maxOfOrNull { it.peakKg }
                val r = list.filter { it.hand == Hand.RIGHT.code }.maxOfOrNull { it.peakKg }
                if (l == null || r == null) null else StrengthMath.asymmetry(l, r)?.let { GripAsymmetry(list.first().gripName, it) }
            }

        /** Downsample to ~10 Hz and store as "kg;kg;..." to keep a light telemetry summary. */
        fun summarizeTrace(samples: List<ForceSample>): String? {
            if (samples.isEmpty()) return null
            val out = ArrayList<String>()
            var nextT = samples.first().tMs
            for (s in samples) {
                if (s.tMs >= nextT) {
                    out.add(String.format(java.util.Locale.US, "%.2f", s.kg))
                    nextT = s.tMs + 100
                }
            }
            return out.joinToString(";")
        }
    }
}

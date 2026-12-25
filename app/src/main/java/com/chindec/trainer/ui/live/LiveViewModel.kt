package com.chindec.trainer.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.domain.ForceAnalysis
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PullDetector
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.ui.train.RunnerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A pull detected on the live screen, waiting for the user to assign a hand. */
data class LivePull(
    val samples: List<ForceSample>,
    val peakKg: Double,
    val avgKg: Double,
    val durationSec: Double,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val gripId: Long?,
)

data class SavedPull(val id: Long, val gripId: Long, val gripName: String, val hand: Hand, val peakKg: Double, val avgKg: Double, val timestamp: Long)

data class LiveState(
    val gripId: Long? = null,
    val pulling: Boolean = false,
    val peakKg: Double = 0.0,
    val pending: LivePull? = null,
    val sessionId: Long? = null,
    val saved: List<SavedPull> = emptyList(),
)

/**
 * Free testing: pulls are detected automatically ([PullDetector]); the user assigns each one to
 * a hand. Saved pulls are TEST pulls of an open session, so they immediately become the user's
 * max for that grip/hand and every routine rescales.
 */
class LiveViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()
    private val detector = PullDetector()

    /** Only true while the live screen is on screen: pulls made in a routine are not free tests. */
    private var active = false

    init {
        viewModelScope.launch {
            c.force.samples.collect { s ->
                if (!active) return@collect
                detector.thresholdKg = c.settings.settings.value.analysis.startThresholdKg
                val finished = detector.onSample(s)
                _state.update { st -> st.copy(pulling = detector.isPulling, peakKg = maxOf(st.peakKg, s.kg)) }
                if (finished != null) onPull(finished)
            }
        }
        viewModelScope.launch {
            c.grips.collect { gs ->
                val cur = _state.value.gripId
                if (cur == null || gs.none { it.id == cur }) _state.update { it.copy(gripId = gs.firstOrNull()?.id) }
            }
        }
        viewModelScope.launch {
            // Switching user closes the open test session (pulls belong to one user).
            c.activeProfile.map { it?.id }.distinctUntilChanged().drop(1).collect {
                _state.update { it.copy(pending = null, peakKg = 0.0) }
                closeSession()
            }
        }
    }

    private fun onPull(samples: List<ForceSample>) {
        val m = ForceAnalysis.analyze(samples, c.settings.settings.value.analysis) ?: return
        _state.update {
            it.copy(
                pending = LivePull(samples, m.peakKg, m.avgKg, m.durationSec, m.windowStartMs, m.windowEndMs, it.gripId),
            )
        }
    }

    /** Called as the live screen starts / stops being visible. */
    fun setActive(on: Boolean) {
        if (active == on) return
        active = on
        // Start every visit with a clean detector: half a pull from before must not be joined
        // to the next one.
        detector.reset()
        _state.update { it.copy(pulling = false) }
    }

    fun selectGrip(id: Long) = _state.update { it.copy(gripId = id, pending = it.pending?.copy(gripId = id)) }

    fun resetPeak() = _state.update { it.copy(peakKg = 0.0) }

    fun discardPending() = _state.update { it.copy(pending = null) }

    fun savePending(hand: Hand) {
        val st = _state.value
        val p = st.pending ?: return
        val gripId = p.gripId ?: st.gripId ?: return
        _state.update { it.copy(pending = null) }
        viewModelScope.launch {
            val profile = c.activeProfile.value ?: return@launch
            val grip = c.repo.grip(gripId) ?: return@launch
            val sessionId = _state.value.sessionId ?: c.repo.createSession(
                SessionEntity(
                    profileId = profile.id,
                    profileName = profile.name,
                    type = SessionType.TEST.name,
                    bodyWeightKg = profile.bodyWeightKg,
                ),
            ).also { id -> _state.update { it.copy(sessionId = id) } }
            val now = System.currentTimeMillis()
            val id = c.repo.addPull(
                PullEntity(
                    sessionId = sessionId,
                    gripId = grip.id,
                    gripName = grip.name,
                    hand = hand.code,
                    setType = SetType.TEST.name,
                    setIndex = _state.value.saved.count { it.gripId == grip.id && it.hand == hand } + 1,
                    timestamp = now,
                    peakKg = p.peakKg,
                    avgKg = p.avgKg,
                    durationSec = p.durationSec,
                    sampleCount = p.samples.size,
                    sampleRateHz = if (p.durationSec > 0) p.samples.size / p.durationSec else 0.0,
                    traceSummary = RunnerViewModel.traceSummary(p.samples),
                ),
            )
            _state.update { it.copy(saved = it.saved + SavedPull(id, grip.id, grip.name, hand, p.peakKg, p.avgKg, now)) }
        }
    }

    fun deleteSaved(id: Long) {
        viewModelScope.launch {
            c.repo.deletePull(id)
            _state.update { it.copy(saved = it.saved.filterNot { s -> s.id == id }) }
        }
    }

    fun finish(freshness: Freshness?, pain: PainStatus?, notes: String) {
        val sessionId = _state.value.sessionId
        _state.update { it.copy(sessionId = null, saved = emptyList(), pending = null, peakKg = 0.0) }
        if (sessionId == null) return
        c.appScope.launch {
            val s = c.repo.session(sessionId) ?: return@launch
            if (c.repo.pullCount(sessionId) == 0) {
                c.repo.deleteSession(sessionId)
            } else {
                c.repo.updateSession(
                    s.copy(endedAt = System.currentTimeMillis(), freshness = freshness?.name, painStatus = pain?.name, notes = notes.trim()),
                )
            }
        }
    }

    private fun closeSession() {
        val sessionId = _state.value.sessionId ?: return
        _state.update { it.copy(sessionId = null, saved = emptyList(), pending = null) }
        c.appScope.launch { endOrDelete(sessionId) }
    }

    private suspend fun endOrDelete(sessionId: Long) {
        val s = c.repo.session(sessionId) ?: return
        if (c.repo.pullCount(sessionId) == 0) c.repo.deleteSession(sessionId)
        else if (s.endedAt == null) c.repo.updateSession(s.copy(endedAt = System.currentTimeMillis()))
    }

    override fun onCleared() {
        val sessionId = _state.value.sessionId ?: return
        c.appScope.launch { endOrDelete(sessionId) }
    }
}

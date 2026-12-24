package com.chindec.trainer.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.TrainingRepository
import com.chindec.trainer.domain.CsvExporter
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryFilter(
    val profileId: Long? = null,
    val gripId: Long? = null,
    val hand: Hand? = null,
    val showPctBw: Boolean = false,
)

data class SessionView(val session: SessionEntity, val pulls: List<PullEntity>, val asymmetry: Map<Long, Double>)

data class TrendPoint(val t: Long, val value: Double)

data class HistoryUi(
    val filter: HistoryFilter = HistoryFilter(),
    val profiles: List<ProfileEntity> = emptyList(),
    val grips: List<GripEntity> = emptyList(),
    val sessions: List<SessionView> = emptyList(),
    val trendGripName: String? = null,
    val peak: Map<Hand, List<TrendPoint>> = emptyMap(),
    val avg: Map<Hand, List<TrendPoint>> = emptyMap(),
    val asymmetry: List<TrendPoint> = emptyList(),
)

class HistoryViewModel(private val c: AppContainer) : ViewModel() {
    private val filter = MutableStateFlow(HistoryFilter())

    val ui: StateFlow<HistoryUi> = combine(
        filter,
        c.repo.observeProfiles(),
        c.repo.observeGrips(),
        c.repo.observeSessions(),
        c.repo.observePulls(),
    ) { f, profiles, grips, sessions, pulls -> build(f, profiles, grips, sessions, pulls) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUi())

    fun setProfile(id: Long?) = filter.update { it.copy(profileId = id) }
    fun setGrip(id: Long?) = filter.update { it.copy(gripId = id) }
    fun setHand(h: Hand?) = filter.update { it.copy(hand = h) }
    fun setPctBw(v: Boolean) = filter.update { it.copy(showPctBw = v) }

    fun deleteSession(id: Long) {
        viewModelScope.launch { c.repo.deleteSession(id) }
    }

    suspend fun buildCsv(): String = CsvExporter.toCsv(c.repo.exportRows())

    private fun build(
        f: HistoryFilter,
        profiles: List<ProfileEntity>,
        grips: List<GripEntity>,
        sessions: List<SessionEntity>,
        pulls: List<PullEntity>,
    ): HistoryUi {
        val sessionsById = sessions.associateBy { it.id }
        val asymAll = TrainingRepository.sessionAsymmetry(pulls)
        val filteredPulls = pulls.filter { p ->
            val s = sessionsById[p.sessionId] ?: return@filter false
            (f.profileId == null || s.profileId == f.profileId) &&
                (f.gripId == null || p.gripId == f.gripId) &&
                (f.hand == null || p.hand == f.hand.code)
        }
        val pullsBySession = filteredPulls.groupBy { it.sessionId }
        val views = sessions
            .filter { f.profileId == null || it.profileId == f.profileId }
            .filter { pullsBySession.containsKey(it.id) || (f.gripId == null && f.hand == null) }
            .map { s ->
                SessionView(
                    session = s,
                    pulls = pullsBySession[s.id].orEmpty(),
                    asymmetry = asymAll.filterKeys { it.first == s.id }.mapKeys { it.key.second },
                )
            }

        // Progression is based on TEST pulls of one grip.
        val testPulls = pulls.filter { p ->
            val s = sessionsById[p.sessionId]
            s != null && p.setType == SetType.TEST.name && (f.profileId == null || s.profileId == f.profileId)
        }
        val trendGrip = f.gripId ?: testPulls.lastOrNull()?.gripId
        val gripPulls = testPulls.filter { it.gripId == trendGrip }
        fun value(kg: Double, s: SessionEntity): Double =
            if (f.showPctBw) StrengthMath.pctBodyWeight(kg, s.bodyWeightKg) ?: 0.0 else kg
        val hands = if (f.hand != null) listOf(f.hand) else Hand.entries.toList()
        val peak = HashMap<Hand, List<TrendPoint>>()
        val avg = HashMap<Hand, List<TrendPoint>>()
        for (h in hands) {
            val bySession = gripPulls.filter { it.hand == h.code }.groupBy { it.sessionId }
            peak[h] = bySession.mapNotNull { (sid, list) ->
                val s = sessionsById[sid] ?: return@mapNotNull null
                TrendPoint(s.startedAt, value(list.maxOf { it.peakKg }, s))
            }.sortedBy { it.t }
            avg[h] = bySession.mapNotNull { (sid, list) ->
                val s = sessionsById[sid] ?: return@mapNotNull null
                TrendPoint(s.startedAt, value(list.maxOf { it.avgKg }, s))
            }.sortedBy { it.t }
        }
        val asymSeries = gripPulls.map { it.sessionId }.distinct().mapNotNull { sid ->
            val a = asymAll[sid to (trendGrip ?: -1L)] ?: return@mapNotNull null
            val s = sessionsById[sid] ?: return@mapNotNull null
            TrendPoint(s.startedAt, a)
        }.sortedBy { it.t }

        return HistoryUi(
            filter = f,
            profiles = profiles,
            grips = grips,
            sessions = views,
            trendGripName = grips.firstOrNull { it.id == trendGrip }?.name ?: gripPulls.firstOrNull()?.gripName,
            peak = peak,
            avg = avg,
            asymmetry = asymSeries,
        )
    }
}

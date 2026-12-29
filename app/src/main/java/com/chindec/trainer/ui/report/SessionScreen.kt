package com.chindec.trainer.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.pastSessionsOf
import com.chindec.trainer.data.toReportPull
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.enumOrNull
import com.chindec.trainer.ui.components.EmptyNote
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.ScreenScaffold
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtDateTime
import com.chindec.trainer.ui.components.freshnessRes
import com.chindec.trainer.ui.components.gripNameFor
import com.chindec.trainer.ui.components.painRes
import com.chindec.trainer.ui.components.routineTitle
import com.chindec.trainer.ui.components.setTypeRes
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionScreenState(
    val loading: Boolean = true,
    val session: SessionEntity? = null,
    val pulls: List<PullEntity> = emptyList(),
    /** The user's saved sessions, to compare this one with. */
    val past: List<PastSession> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    val state: StateFlow<SessionScreenState> = c.repo.observeSession(id)
        .flatMapLatest { s ->
            if (s == null) {
                flowOf(SessionScreenState(loading = false))
            } else {
                combine(c.repo.observeSessions(s.profileId), c.repo.observePulls(s.profileId)) { sessions, pulls ->
                    SessionScreenState(false, s, pulls.filter { it.sessionId == s.id }, pastSessionsOf(sessions, pulls))
                }.flowOn(Dispatchers.Default)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionScreenState())

    /** Deletes the session; it outlives this screen, which closes right away. */
    fun delete() {
        c.appScope.launch { c.repo.deleteSession(id) }
    }
}

@Composable
fun SessionScreen(container: AppContainer, sessionId: Long, onBack: () -> Unit) {
    val vm: SessionViewModel = viewModel(key = "session-$sessionId") { SessionViewModel(container, sessionId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val grips by container.grips.collectAsStateWithLifecycle()
    val routines by remember { container.repo.observeRoutines() }.collectAsStateWithLifecycle(emptyList())
    val session = state.session
    if (session == null) {
        ScreenScaffold(title = stringResource(R.string.session_training), topLevel = false, onBack = onBack, showProfile = false) { pad ->
            if (!state.loading) EmptyNote(stringResource(R.string.session_not_found), Modifier.padding(pad))
        }
        return
    }
    SessionContent(
        session = session,
        pulls = state.pulls,
        past = state.past,
        grips = grips,
        routines = routines,
        onBack = onBack,
        onDelete = {
            vm.delete()
            onBack()
        },
    )
}

/** A saved session: its report against the sessions before it, every pull, and delete. */
@Composable
fun SessionContent(
    session: SessionEntity,
    pulls: List<PullEntity>,
    past: List<PastSession>,
    grips: List<GripEntity>,
    routines: List<RoutineEntity>,
    onBack: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val routine = routines.firstOrNull { it.id == session.routineId }
    val title = when {
        routine != null -> routineTitle(routine)
        session.routineName != null -> session.routineName
        session.type == SessionType.TEST.name -> stringResource(R.string.session_test)
        else -> stringResource(R.string.session_training)
    }
    val ordered = remember(pulls) { pulls.sortedBy { it.timestamp } }
    val current = remember(ordered, session.loadFactor) { ordered.map { it.toReportPull(session.loadFactor) } }
    val report = remember(current) { SessionAnalysis.report(current) }
    val history = remember(current, past, session) { SessionAnalysis.history(current, session.routineId, session.startedAt, past) }
    // From the first pull to the end of the last (the session's end also counts the time spent saving it).
    val durationSec = ordered.lastOrNull()?.let { last -> ((last.timestamp - ordered.first().timestamp) / 1000.0 + last.durationSec).toInt() }
    ScreenScaffold(title = title, topLevel = false, onBack = onBack, showProfile = false) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary") {
                SessionSummary(report, history, fmtDateTime(session.startedAt), durationSec, pulls.size.toString())
            }
            if (session.freshness != null || session.painStatus != null || session.notes.isNotBlank()) {
                item(key = "checkin") { CheckInPanel(session) }
            }
            if (report.grips.isNotEmpty()) {
                item(key = "pulls") { PullByPullHeader(report.maxTest) }
                items(report.grips, key = { "grip-${it.gripId}" }) { g -> GripPanel(g, gripNameFor(g.gripId, g.gripName, grips), history) }
            }
            if (ordered.isNotEmpty()) item(key = "all") { AllPulls(ordered, grips) }
            item(key = "delete") {
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.action_delete_session), color = AppTheme.colors.bad) }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_session_title)) },
            text = { Text(stringResource(R.string.delete_session_text)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** How it felt: condition and fingers, and the notes. */
@Composable
private fun CheckInPanel(s: SessionEntity) {
    val fresh = enumOrNull<Freshness>(s.freshness)
    val pain = enumOrNull<PainStatus>(s.painStatus)
    Panel(title = stringResource(R.string.checkin_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fresh != null) Pill(stringResource(freshnessRes(fresh)), MaterialTheme.colorScheme.onSurfaceVariant)
            if (pain != null) {
                Pill(
                    stringResource(painRes(pain)),
                    when (pain) {
                        PainStatus.GREEN -> AppTheme.colors.good
                        PainStatus.AMBER -> AppTheme.colors.warn
                        PainStatus.RED -> AppTheme.colors.bad
                    },
                )
            }
        }
        if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Every saved pull, in order: hand, grip, set and what it did. */
@Composable
private fun AllPulls(pulls: List<PullEntity>, grips: List<GripEntity>) {
    Panel(title = stringResource(R.string.all_pulls)) {
        pulls.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                HandBadge(Hand.fromCode(p.hand), size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(gripNameFor(p.gripId, p.gripName, grips), style = MaterialTheme.typography.bodySmall)
                    val type = enumOrNull<SetType>(p.setType)
                    Text(
                        (type?.let { stringResource(setTypeRes(it)) } ?: p.setType) + " " + p.setIndex +
                            (p.targetKg?.let { " · " + stringResource(R.string.target_short, fmt(it, 1)) } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(stringResource(R.string.peak_avg_value, fmt(p.peakKg, 1), fmt(p.avgKg, 1)), style = MaterialTheme.typography.bodySmall)
                p.timeInZonePct?.let {
                    Spacer(Modifier.width(6.dp))
                    Pill(stringResource(R.string.in_zone_value, fmt(it, 0)), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

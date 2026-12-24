package com.chindec.trainer.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.domain.CsvExporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModel(private val c: AppContainer) : ViewModel() {
    private val profileId = c.activeProfile.map { it?.id }.distinctUntilChanged()

    val sessions: StateFlow<List<SessionEntity>> = profileId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else c.repo.observeSessions(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pulls: StateFlow<List<PullEntity>> = profileId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else c.repo.observePulls(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteSession(id: Long) {
        viewModelScope.launch { c.repo.deleteSession(id) }
    }

    /** CSV of every session of every user (UTF-8 with BOM so spreadsheet apps detect the encoding). */
    suspend fun exportCsv(): String = "\uFEFF" + CsvExporter.toCsv(c.repo.exportRows())
}

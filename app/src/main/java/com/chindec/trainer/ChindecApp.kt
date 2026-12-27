package com.chindec.trainer

import android.app.Application
import com.chindec.trainer.ble.BleScanner
import com.chindec.trainer.ble.CuePlayer
import com.chindec.trainer.ble.ForceRepository
import com.chindec.trainer.data.AppDatabase
import com.chindec.trainer.data.BackupManager
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.SettingsRepository
import com.chindec.trainer.data.TrainingRepository
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.WarmGrips
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChindecApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency container (keeps the dependency list minimal). */
@OptIn(ExperimentalCoroutinesApi::class)
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsRepository(app, appScope)
    val db = AppDatabase.build(app)
    val repo = TrainingRepository(db)
    val backup = BackupManager(app, db, settings, repo)
    val scanner = BleScanner(app, appScope)
    val force = ForceRepository(scanner, settings, appScope)
    val cues = CuePlayer(app, settings)
    /** Grips each user pulled hard on lately: sessions leave them out of their warm-up. */
    val warmGrips = WarmGrips()

    val profiles: StateFlow<List<ProfileEntity>> =
        repo.observeProfiles().stateIn(appScope, SharingStarted.Eagerly, emptyList())

    val grips: StateFlow<List<GripEntity>> =
        repo.observeGrips().stateIn(appScope, SharingStarted.Eagerly, emptyList())

    /** The selected user (falls back to the first one). */
    val activeProfile: StateFlow<ProfileEntity?> =
        combine(profiles, settings.settings) { list, s -> list.firstOrNull { it.id == s.activeProfileId } ?: list.firstOrNull() }
            .stateIn(appScope, SharingStarted.Eagerly, null)

    /** Current maxes of the selected user, per grip and hand. */
    val baselines: StateFlow<BaselineSet> = activeProfile.map { it?.id }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(BaselineSet()) else repo.observeBaselines(id) }
        .stateIn(appScope, SharingStarted.Eagerly, BaselineSet())

    init {
        appScope.launch {
            repo.ensureProfile(app.getString(R.string.default_profile_name))?.let { id ->
                settings.update { it.copy(activeProfileId = id) }
            }
            repo.syncPresets()
        }
    }
}

package com.chindec.trainer

import android.app.Application
import androidx.work.Configuration
import com.chindec.trainer.ble.BleScanner
import com.chindec.trainer.ble.CuePlayer
import com.chindec.trainer.ble.ForceRepository
import com.chindec.trainer.data.AppDatabase
import com.chindec.trainer.data.BackupManager
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.RewardsRepository
import com.chindec.trainer.data.SettingsRepository
import com.chindec.trainer.data.TrainingRepository
import com.chindec.trainer.domain.Achievements
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.WarmGrips
import com.chindec.trainer.notify.DailyCheck
import com.chindec.trainer.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChindecApp : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    /** WorkManager starts on demand with this (its start-up initializer is removed in the manifest). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifier.createChannels(this)
        container.appScope.launch {
            var first = true
            container.settings.stored
                .map { (it.streakReminders || it.rewardNotifications) to it.reminderHour }
                .distinctUntilChanged()
                .collect { (on, hour) ->
                    // Kept as scheduled at start-up (this process may have been started to run it);
                    // rescheduled when the user changes the reminders.
                    DailyCheck.schedule(this@ChindecApp, on, hour, replace = !first)
                    first = false
                }
        }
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

    val rewards = RewardsRepository(repo, settings)

    /** Today, moved on when the app comes back to the front ([refreshDay]). */
    val today = MutableStateFlow(rewards.today())

    fun refreshDay() {
        today.value = rewards.today()
    }

    /** Whether this app may post notifications (checked again when it comes back to the front). */
    val notificationsAllowed = MutableStateFlow(Notifier.allowed(app))

    /** Streak, stats, records and badges of the selected user (null while loading). */
    val gamification: StateFlow<Gamification?> = activeProfile.map { it?.id }.distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) {
                flowOf<Gamification?>(null)
            } else {
                combine(repo.observeLog(id), repo.observeAllGrips(), today) { log, grips, day ->
                    Achievements.compute(log, day, rewards.zone(), TrainingRepository.gripSets(grips))
                }
            }
        }
        .stateIn(appScope, SharingStarted.Eagerly, null)

    /** Badges the selected user earned and hasn't looked at yet. */
    val unseenBadges: StateFlow<Set<Badge>> = combine(gamification, activeProfile, settings.settings) { g, p, s ->
        if (g == null || p == null) {
            emptySet<Badge>()
        } else {
            val seen = s.seenBadges[p.id].orEmpty()
            g.unlocked.filterTo(LinkedHashSet<Badge>()) { it.key !in seen }
        }
    }.stateIn(appScope, SharingStarted.Eagerly, emptySet<Badge>())

    /** The selected user's look; back to slate if it is no longer unlocked. */
    val look: StateFlow<Look> = combine(gamification, activeProfile, settings.settings) { g, p, s ->
        val chosen = p?.let { Look.byKey(s.looks[it.id]) } ?: Look.SLATE
        if (g == null || g.isUnlocked(chosen)) chosen else Look.SLATE
    }.distinctUntilChanged().stateIn(appScope, SharingStarted.Eagerly, Look.SLATE)

    init {
        appScope.launch {
            repo.ensureProfile(app.getString(R.string.default_profile_name))?.let { id ->
                settings.update { it.copy(activeProfileId = id) }
            }
            repo.syncPresets()
        }
    }
}

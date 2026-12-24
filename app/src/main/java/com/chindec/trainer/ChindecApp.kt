package com.chindec.trainer

import android.app.Application
import com.chindec.trainer.ble.BleScanner
import com.chindec.trainer.ble.CuePlayer
import com.chindec.trainer.ble.ForceRepository
import com.chindec.trainer.data.AppDatabase
import com.chindec.trainer.data.SettingsRepository
import com.chindec.trainer.data.TrainingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsRepository(app, appScope)
    val repo = TrainingRepository(AppDatabase.build(app))
    val scanner = BleScanner(app, appScope)
    val force = ForceRepository(scanner, settings, appScope)
    val cues = CuePlayer(app, settings)

    init {
        appScope.launch { repo.ensureSeeded(settings) }
    }
}

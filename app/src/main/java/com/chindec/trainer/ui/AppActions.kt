package com.chindec.trainer.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.data.ProfileEntity

/** System actions provided by the activity (permissions, settings screens). */
class AppActions(
    val requestPermissions: () -> Unit = {},
    val enableBluetooth: () -> Unit = {},
    val openAppSettings: () -> Unit = {},
    val openLocationSettings: () -> Unit = {},
    /** Asks for the notification permission, or opens the app's notification settings. */
    val requestNotifications: () -> Unit = {},
)

val LocalAppActions = staticCompositionLocalOf { AppActions() }

/** Navigation + app-wide actions. Defaults are no-ops so screens render in previews/tests. */
class NavActions(
    val back: () -> Unit = {},
    val openInspector: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val runRoutine: (Long) -> Unit = {},
    val testGrip: (Long) -> Unit = {},
    val editRoutine: (Long) -> Unit = {},
    val newRoutine: () -> Unit = {},
    val selectProfile: (Long) -> Unit = {},
    val openRewards: () -> Unit = {},
    val openSession: (Long) -> Unit = {},
)

val LocalNav = staticCompositionLocalOf { NavActions() }

/** App-wide state shown in every top bar: scale link + users. */
data class Chrome(
    val link: LinkState = LinkState(LinkStatus.IDLE),
    val profiles: List<ProfileEntity> = emptyList(),
    val active: ProfileEntity? = null,
)

val LocalChrome = compositionLocalOf { Chrome() }

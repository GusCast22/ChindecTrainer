package com.chindec.trainer.ui

import androidx.compose.runtime.staticCompositionLocalOf

class AppActions(
    val requestPermissions: () -> Unit = {},
    val enableBluetooth: () -> Unit = {},
    val openAppSettings: () -> Unit = {},
    val openLocationSettings: () -> Unit = {},
)

val LocalAppActions = staticCompositionLocalOf { AppActions() }

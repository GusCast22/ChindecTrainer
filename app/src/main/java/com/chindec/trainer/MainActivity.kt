package com.chindec.trainer

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import com.chindec.trainer.ble.BlePermissions
import com.chindec.trainer.ui.AppActions
import com.chindec.trainer.ui.ChindecAppUi
import com.chindec.trainer.ui.LocalAppActions
import com.chindec.trainer.ui.theme.ChindecTheme

class MainActivity : ComponentActivity() {

    private val container: AppContainer get() = (application as ChindecApp).container

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { container.scanner.start() }

    private val enableBtLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { container.scanner.start() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val actions = AppActions(
            requestPermissions = { permissionLauncher.launch(BlePermissions.requested()) },
            enableBluetooth = {
                try {
                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                } catch (e: Exception) {
                    safeStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
            },
            openAppSettings = {
                safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            },
            openLocationSettings = { safeStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        )
        setContent {
            ChindecTheme {
                CompositionLocalProvider(LocalAppActions provides actions) {
                    ChindecAppUi(container)
                }
            }
        }
        if (savedInstanceState == null && !BlePermissions.hasRequired(this)) {
            permissionLauncher.launch(BlePermissions.requested())
        }
    }

    private fun safeStart(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // no handler
        }
    }

    override fun onStart() {
        super.onStart()
        container.scanner.start()
    }

    override fun onStop() {
        container.scanner.stop()
        super.onStop()
    }
}

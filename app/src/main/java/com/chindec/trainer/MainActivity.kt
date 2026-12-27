package com.chindec.trainer

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chindec.trainer.ble.BlePermissions
import com.chindec.trainer.notify.Notifier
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

    private val notificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshNotifications() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val actions = AppActions(
            requestPermissions = this::requestScanPermissions,
            enableBluetooth = {
                try {
                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                } catch (e: Exception) {
                    safeStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
            },
            openAppSettings = this::openAppSettings,
            openLocationSettings = { safeStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            requestNotifications = this::requestNotifications,
        )
        setContent {
            val look by container.look.collectAsStateWithLifecycle()
            ChindecTheme(look = look) {
                CompositionLocalProvider(LocalAppActions provides actions) {
                    ChindecAppUi(container)
                }
            }
        }
        if (savedInstanceState == null && !BlePermissions.hasRequired(this)) askPermissions()
    }

    private val permissionPrefs by lazy { getSharedPreferences("permissions", MODE_PRIVATE) }

    private fun askPermissions() {
        permissionPrefs.edit().putBoolean(KEY_ASKED, true).apply()
        permissionLauncher.launch(BlePermissions.requested())
    }

    /**
     * The banner's "Grant": once the user has refused for good, Android no longer shows the
     * dialog (the request returns at once), so open this app's settings page instead.
     */
    private fun requestScanPermissions() {
        val missing = BlePermissions.missing(this)
        val blocked = permissionPrefs.getBoolean(KEY_ASKED, false) && missing.isNotEmpty() &&
            missing.none { shouldShowRequestPermissionRationale(it) }
        if (blocked) openAppSettings() else askPermissions()
    }

    /**
     * Android 13+ asks once or twice; after that (or when notifications were switched off by hand,
     * or on older Android) the app's notification settings open instead.
     */
    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val blocked = permissionPrefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            if (!blocked) {
                permissionPrefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        safeStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun refreshNotifications() {
        container.notificationsAllowed.value = Notifier.allowed(this)
    }

    private fun openAppSettings() {
        safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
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

    override fun onResume() {
        super.onResume()
        refreshNotifications()
        container.refreshDay()
    }

    override fun onStop() {
        container.scanner.stop()
        super.onStop()
    }

    private companion object {
        const val KEY_ASKED = "asked_scan_permissions"
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
    }
}

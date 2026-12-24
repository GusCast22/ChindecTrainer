package com.chindec.trainer.ble

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * We do NOT assert `neverForLocation`, because Android may then filter some advertisements, so
 * precise location is required on every API level for scan results to be delivered.
 */
object BlePermissions {
    /** Permissions without which no scan results arrive. */
    fun required(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    /** Everything we ask for (COARSE must accompany FINE on Android 12+). */
    fun requested(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        }

    fun missing(context: Context): List<String> = required().filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    fun hasRequired(context: Context): Boolean = missing(context).isEmpty()

    fun describeMissing(context: Context): String {
        val missing = missing(context)
        val parts = ArrayList<String>()
        if (missing.contains(Manifest.permission.BLUETOOTH_SCAN)) parts.add("Nearby devices")
        if (missing.contains(Manifest.permission.ACCESS_FINE_LOCATION)) parts.add("Precise location")
        return if (parts.isEmpty()) "" else parts.joinToString(" + ") + " permission needed to read the scale"
    }
}

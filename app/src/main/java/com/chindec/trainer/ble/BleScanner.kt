package com.chindec.trainer.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Passive BLE advertising scanner. No GATT connection, no bonding: every advertisement's
 * Manufacturer Specific Data is forwarded on [packets].
 *
 * A supervisor loop (every 500 ms) keeps the scan alive: it reacts to Bluetooth being turned
 * on/off, permission changes and scan failures, and replaces a scan that has stopped delivering
 * the scale's packets or has run for 25 min, within Android's limit of 5 scan starts per 30 s
 * ([ScanPolicy]). [ForceRepository] reports each packet from the scale through [onScaleHeard].
 */
@SuppressLint("MissingPermission")
class BleScanner(private val context: Context, scope: CoroutineScope) {

    private val bluetoothManager: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(ScannerState(ScannerStatus.IDLE))
    val state: StateFlow<ScannerState> = _state.asStateFlow()

    private val _packets = MutableSharedFlow<RawPacket>(
        extraBufferCapacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val packets: SharedFlow<RawPacket> = _packets.asSharedFlow()

    private val _devices = MutableStateFlow<List<SeenDevice>>(emptyList())
    val devices: StateFlow<List<SeenDevice>> = _devices.asStateFlow()

    private val seen = ConcurrentHashMap<String, SeenDevice>()
    private val lock = Any()

    /** Start budget, error cool-down and the quiet-scan watchdog; guarded by [lock]. */
    private val policy = ScanPolicy()

    @Volatile private var wantScan = false
    private var scanning = false
    private var lastError: ScanError? = null
    private var lastErrorCode: Int? = null
    /** When the scale was last heard; written by [onScaleHeard], read by the supervisor. */
    @Volatile private var scaleHeardAt = 0L

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handle(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { handle(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "Scan failed with code $errorCode")
            synchronized(lock) {
                scanning = false
                policy.onFailed(SystemClock.elapsedRealtime())
                lastError = errorKind(errorCode)
                lastErrorCode = errorCode
            }
            _state.value = ScannerState(ScannerStatus.ERROR, error = errorKind(errorCode), errorCode = errorCode)
        }
    }

    init {
        scope.launch {
            while (isActive) {
                delay(500)
                supervise()
            }
        }
    }

    fun start() {
        synchronized(lock) { policy.onUserReturned() }
        wantScan = true
        supervise()
    }

    fun stop() {
        wantScan = false
        supervise()
    }

    /** A packet from the scale arrived: the scan is delivering. */
    fun onScaleHeard() {
        scaleHeardAt = SystemClock.elapsedRealtime()
    }

    private fun handle(result: ScanResult) {
        val record = result.scanRecord
        val mfg = ArrayList<MfgEntry>()
        val sparse = record?.manufacturerSpecificData
        if (sparse != null) {
            for (i in 0 until sparse.size()) {
                val value = sparse.valueAt(i) ?: continue
                mfg.add(MfgEntry(sparse.keyAt(i), value))
            }
        }
        val address = result.device.address
        val previous = seen[address]
        val name = record?.deviceName ?: safeName(result) ?: previous?.name
        val now = SystemClock.elapsedRealtime()
        seen[address] = SeenDevice(
            address = address,
            name = name,
            rssi = result.rssi,
            lastSeenMs = now,
            packetCount = (previous?.packetCount ?: 0L) + 1,
            companyIds = mfg.map { it.companyId },
        )
        _packets.tryEmit(
            RawPacket(
                address = address,
                name = name,
                rssi = result.rssi,
                timestampMs = result.timestampNanos / 1_000_000L,
                manufacturer = mfg,
                rawRecord = record?.bytes,
            ),
        )
    }

    private fun safeName(result: ScanResult): String? = try {
        result.device.name
    } catch (e: SecurityException) {
        null
    }

    private fun supervise() {
        try {
            superviseOnce()
        } catch (e: RuntimeException) {
            // A misbehaving Bluetooth stack must not take the app down: the next tick tries again.
            Log.w(TAG, "Scan supervisor", e)
        }
    }

    private fun superviseOnce() {
        val now = SystemClock.elapsedRealtime()
        val newState: ScannerState
        synchronized(lock) {
            val a = adapter
            newState = when {
                a == null -> {
                    scanning = false
                    ScannerState(ScannerStatus.NO_BLUETOOTH)
                }
                !BlePermissions.hasRequired(context) -> {
                    scanning = false
                    ScannerState(ScannerStatus.PERMISSION_MISSING, missing = BlePermissions.missingKinds(context))
                }
                !a.isEnabled -> {
                    scanning = false
                    ScannerState(ScannerStatus.BLUETOOTH_OFF)
                }
                !wantScan -> {
                    stopInternal(a)
                    ScannerState(ScannerStatus.IDLE)
                }
                else -> {
                    policy.onHeard(scaleHeardAt)
                    if (scanning && policy.shouldRestart(now)) {
                        Log.i(TAG, "Restarting the scan: the scale went quiet or the scan is due a refresh")
                        stopInternal(a)
                    }
                    if (!scanning && policy.canStart(now)) tryStart(a, now)
                    if (scanning) {
                        ScannerState(ScannerStatus.SCANNING, locationOff = !isLocationOn())
                    } else {
                        ScannerState(ScannerStatus.ERROR, error = lastError ?: ScanError.RESTARTING, errorCode = lastErrorCode)
                    }
                }
            }
        }
        _state.value = newState
        publishDevices(now)
    }

    private fun tryStart(a: BluetoothAdapter, now: Long) {
        val scanner = a.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setReportDelay(0L)
            .build()
        // After Bluetooth was switched off and on, the stack may still hold the old registration of
        // this callback (we never got to stop it); starting again would fail with ALREADY_STARTED.
        runCatching { scanner.stopScan(callback) }
        try {
            scanner.startScan(null, settings, callback)
            scanning = true
            policy.onStarted(now)
            lastError = null
            lastErrorCode = null
        } catch (e: SecurityException) {
            failStart(now, ScanError.PERMISSION_DENIED)
        } catch (e: RuntimeException) {
            // IllegalStateException while Bluetooth turns off; some stacks throw a NullPointerException
            // or a wrapped DeadObjectException while Bluetooth restarts.
            Log.w(TAG, "startScan", e)
            failStart(now, ScanError.NOT_READY)
        }
    }

    private fun failStart(now: Long, error: ScanError) {
        policy.onFailed(now)
        lastError = error
        lastErrorCode = null
    }

    private fun stopInternal(a: BluetoothAdapter) {
        if (!scanning) return
        scanning = false
        try {
            a.bluetoothLeScanner?.stopScan(callback)
        } catch (e: RuntimeException) {
            // Bluetooth off or restarting: the registration goes with it.
        }
    }

    private fun isLocationOn(): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return true
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    private fun publishDevices(now: Long) {
        seen.entries.removeIf { now - it.value.lastSeenMs > DEVICE_TTL_MS }
        _devices.value = seen.values.sortedByDescending { it.rssi }
    }

    private fun errorKind(code: Int): ScanError = when (code) {
        ScanCallback.SCAN_FAILED_ALREADY_STARTED -> ScanError.ALREADY_STARTED
        ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> ScanError.REGISTRATION_FAILED
        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> ScanError.UNSUPPORTED
        ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> ScanError.INTERNAL
        5 -> ScanError.OUT_OF_RESOURCES
        6 -> ScanError.TOO_FREQUENT
        else -> ScanError.OTHER
    }

    companion object {
        private const val TAG = "BleScanner"
        private const val DEVICE_TTL_MS = 30_000L
    }
}

package com.chindec.trainer.ble

/** One Manufacturer Specific Data entry; [data] EXCLUDES the 2-byte company ID (Android semantics). */
class MfgEntry(val companyId: Int, val data: ByteArray)

class RawPacket(
    val address: String,
    val name: String?,
    val rssi: Int,
    /** elapsedRealtime-based reception time. */
    val timestampMs: Long,
    val manufacturer: List<MfgEntry>,
    val rawRecord: ByteArray?,
)

data class SeenDevice(
    val address: String,
    val name: String?,
    val rssi: Int,
    val lastSeenMs: Long,
    val packetCount: Long,
    val companyIds: List<Int>,
)

enum class ScannerStatus { NO_BLUETOOTH, PERMISSION_MISSING, BLUETOOTH_OFF, IDLE, SCANNING, ERROR }

enum class PermissionKind { NEARBY_DEVICES, LOCATION }

enum class ScanError { ALREADY_STARTED, REGISTRATION_FAILED, UNSUPPORTED, INTERNAL, OUT_OF_RESOURCES, TOO_FREQUENT, PERMISSION_DENIED, NOT_READY, RESTARTING, OTHER }

/** Structured scanner state: the UI turns it into (localized) text. */
data class ScannerState(
    val status: ScannerStatus,
    val missing: Set<PermissionKind> = emptySet(),
    val error: ScanError? = null,
    val errorCode: Int? = null,
    val locationOff: Boolean = false,
)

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

data class ScannerState(
    val status: ScannerStatus,
    val message: String? = null,
    val locationOff: Boolean = false,
)

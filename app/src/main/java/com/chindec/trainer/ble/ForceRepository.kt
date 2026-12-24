package com.chindec.trainer.ble

import android.os.SystemClock
import com.chindec.trainer.data.SettingsRepository
import com.chindec.trainer.domain.DecodeResult
import com.chindec.trainer.domain.DecoderConfig
import com.chindec.trainer.domain.ForceDecoder
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.RejectReason
import com.chindec.trainer.domain.SpikeFilter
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

enum class LinkStatus { NO_BLUETOOTH, PERMISSION_MISSING, BLUETOOTH_OFF, IDLE, SCANNING, RECEIVING, STALE, ERROR }

/** Structured link state (no UI text): the UI composes localized messages from it. */
data class LinkState(
    val status: LinkStatus,
    val deviceName: String? = null,
    val address: String? = null,
    val rssi: Int? = null,
    val sampleRateHz: Double = 0.0,
    val locationOff: Boolean = false,
    val missing: Set<PermissionKind> = emptySet(),
    val scanError: ScanError? = null,
    val scanErrorCode: Int? = null,
    /** What we are looking for: the selected address or the device-name filter. */
    val target: String = "",
    val targetIsAddress: Boolean = false,
    /** Set while packets arrive but cannot be decoded. */
    val reject: RejectReason? = null,
    val rejectValueKg: Double? = null,
    val secondsSincePacket: Long? = null,
)

/** The latest packet from the active device, with the entry used and the decode outcome. */
class LivePacket(val packet: RawPacket, val entry: MfgEntry?, val decode: DecodeResult)

/**
 * Picks the dynamometer's packets out of the scan stream, decodes them with the user-configurable
 * [DecoderConfig] and exposes live force, a rolling trace and a link status.
 */
class ForceRepository(
    private val scanner: BleScanner,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _liveKg = MutableStateFlow<Double?>(null)
    val liveKg: StateFlow<Double?> = _liveKg.asStateFlow()

    private val _grossKg = MutableStateFlow<Double?>(null)
    val grossKg: StateFlow<Double?> = _grossKg.asStateFlow()

    private val _samples = MutableSharedFlow<ForceSample>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val samples: SharedFlow<ForceSample> = _samples.asSharedFlow()

    private val _trace = MutableStateFlow<List<ForceSample>>(emptyList())
    val trace: StateFlow<List<ForceSample>> = _trace.asStateFlow()

    private val _lastPacket = MutableStateFlow<LivePacket?>(null)
    val lastPacket: StateFlow<LivePacket?> = _lastPacket.asStateFlow()

    private val _link = MutableStateFlow(LinkState(LinkStatus.IDLE))
    val link: StateFlow<LinkState> = _link.asStateFlow()

    private val traceBuffer = java.util.ArrayDeque<ForceSample>()
    private val packetTimes = java.util.ArrayDeque<Long>()
    private val spikeFilter = SpikeFilter(DecoderConfig().spikeThresholdKg)

    @Volatile private var lockedAddress: String? = null
    @Volatile private var lastSelected: String? = null
    @Volatile private var lastMatchedAt = 0L
    @Volatile private var lastRejectReason: RejectReason? = null
    @Volatile private var lastRejectValue: Double? = null
    @Volatile private var lastDevice: RawPacket? = null

    init {
        scope.launch { scanner.packets.collect { onPacket(it) } }
        scope.launch {
            while (isActive) {
                delay(500)
                refreshLink()
            }
        }
    }

    /** Zero the scale at the current gross reading. */
    fun tare() {
        val gross = _grossKg.value ?: return
        _liveKg.value = 0.0
        scope.launch { settings.update { it.copy(decoder = it.decoder.copy(tareKg = gross)) } }
    }

    fun clearTare() {
        scope.launch { settings.update { it.copy(decoder = it.decoder.copy(tareKg = 0.0)) } }
    }

    private fun matches(p: RawPacket, cfg: DecoderConfig, selected: String?): Boolean {
        if (!selected.isNullOrBlank()) return p.address == selected
        if (p.address == lockedAddress) return true
        val filter = cfg.deviceNameFilter.trim()
        if (filter.isNotEmpty() && p.name != null && p.name.contains(filter, ignoreCase = true)) {
            lockedAddress = p.address
            return true
        }
        return false
    }

    private fun onPacket(p: RawPacket) {
        val s = settings.settings.value
        val cfg = s.decoder
        if (s.selectedDeviceAddress != lastSelected) {
            lastSelected = s.selectedDeviceAddress
            lockedAddress = null
            lastMatchedAt = 0L
            spikeFilter.reset()
        }
        if (!matches(p, cfg, s.selectedDeviceAddress)) return

        val now = SystemClock.elapsedRealtime()
        lastMatchedAt = now
        lastDevice = p
        synchronized(packetTimes) {
            packetTimes.addLast(now)
            prune(now)
        }

        val entry = cfg.companyIdFilter?.let { id -> p.manufacturer.firstOrNull { it.companyId == id } }
            ?: p.manufacturer.firstOrNull()
        val decode = if (entry == null) {
            DecodeResult.Rejected(RejectReason.NO_MANUFACTURER_DATA)
        } else {
            ForceDecoder.decode(entry.data, entry.companyId, cfg)
        }
        _lastPacket.value = LivePacket(p, entry, decode)

        when (decode) {
            is DecodeResult.Rejected -> {
                lastRejectReason = decode.reason
                lastRejectValue = decode.valueKg
            }
            is DecodeResult.Ok -> {
                spikeFilter.thresholdKg = cfg.spikeThresholdKg
                if (!spikeFilter.accept(decode.grossKg)) {
                    lastRejectReason = RejectReason.SPIKE
                    lastRejectValue = decode.grossKg
                    return
                }
                lastRejectReason = null
                val sample = ForceSample(p.timestampMs, decode.netKg)
                _grossKg.value = decode.grossKg
                _liveKg.value = decode.netKg
                traceBuffer.addLast(sample)
                while (traceBuffer.isNotEmpty() && sample.tMs - traceBuffer.peekFirst()!!.tMs > TRACE_MS) {
                    traceBuffer.pollFirst()
                }
                _trace.value = traceBuffer.toList()
                _samples.tryEmit(sample)
            }
        }
    }

    private fun prune(now: Long) {
        while (packetTimes.isNotEmpty() && now - packetTimes.peekFirst()!! > RATE_WINDOW_MS) packetTimes.pollFirst()
    }

    private fun refreshLink() {
        val now = SystemClock.elapsedRealtime()
        val rate = synchronized(packetTimes) {
            prune(now)
            packetTimes.size / (RATE_WINDOW_MS / 1000.0)
        }
        val sc = scanner.state.value
        val s = settings.settings.value
        val target = s.selectedDeviceAddress ?: s.decoder.deviceNameFilter
        var reject: RejectReason? = null
        var staleSec: Long? = null
        val status = when (sc.status) {
            ScannerStatus.NO_BLUETOOTH -> LinkStatus.NO_BLUETOOTH
            ScannerStatus.PERMISSION_MISSING -> LinkStatus.PERMISSION_MISSING
            ScannerStatus.BLUETOOTH_OFF -> LinkStatus.BLUETOOTH_OFF
            ScannerStatus.IDLE -> LinkStatus.IDLE
            ScannerStatus.ERROR -> LinkStatus.ERROR
            ScannerStatus.SCANNING -> {
                val since = now - lastMatchedAt
                when {
                    lastMatchedAt == 0L -> LinkStatus.SCANNING
                    since <= STALE_MS -> {
                        reject = lastRejectReason
                        LinkStatus.RECEIVING
                    }
                    else -> {
                        staleSec = since / 1000
                        LinkStatus.STALE
                    }
                }
            }
        }
        if (status != LinkStatus.RECEIVING) {
            _liveKg.value = null
        }
        val dev = lastDevice
        _link.value = LinkState(
            status = status,
            deviceName = dev?.name,
            address = dev?.address,
            rssi = dev?.rssi,
            sampleRateHz = rate,
            locationOff = sc.locationOff,
            missing = sc.missing,
            scanError = sc.error,
            scanErrorCode = sc.errorCode,
            target = target,
            targetIsAddress = s.selectedDeviceAddress != null,
            reject = reject,
            rejectValueKg = if (reject != null) lastRejectValue else null,
            secondsSincePacket = staleSec,
        )
    }

    companion object {
        private const val TRACE_MS = 20_000L
        private const val RATE_WINDOW_MS = 2_000L
        private const val STALE_MS = 2_500L
    }
}

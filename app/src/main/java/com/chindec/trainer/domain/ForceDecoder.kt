package com.chindec.trainer.domain

enum class Endianness { BIG, LITTLE }

/**
 * How to turn a BLE Manufacturer Specific Data payload into kilograms.
 *
 * Offsets are counted on the payload returned by Android's
 * `ScanRecord.getManufacturerSpecificData()`, which already EXCLUDES the 2-byte company ID.
 * Set [offsetIncludesCompanyId] when a firmware/tool documents offsets on the full AD field
 * (company ID little-endian + payload); the decoder then prepends those 2 bytes before indexing.
 */
data class DecoderConfig(
    val byteOffset: Int = 10,
    val byteLength: Int = 2,
    val endianness: Endianness = Endianness.BIG,
    val signed: Boolean = false,
    val divisor: Double = 100.0,
    val tareKg: Double = 0.0,
    val offsetIncludesCompanyId: Boolean = false,
    /** Preferred manufacturer entry. null = first entry of the packet. WH-C06 uses 0x0100. */
    val companyIdFilter: Int? = WH_C06_COMPANY_ID,
    val deviceNameFilter: String = WH_C06_NAME,
    val minKg: Double = -50.0,
    /** WH-C06 label: MAX 300 kg. Anything above ~110% is treated as a glitch. */
    val maxKg: Double = 330.0,
    val rejectSentinels: Boolean = true,
    /** Single-sample jumps larger than this are dropped unless confirmed by the next sample. 0 = off. */
    val spikeThresholdKg: Double = 100.0,
) {
    companion object {
        const val WH_C06_COMPANY_ID = 0x0100
        const val WH_C06_NAME = "IF_B7"
    }
}

sealed interface DecodeResult {
    data class Ok(val raw: Long, val grossKg: Double, val netKg: Double) : DecodeResult
    data class Rejected(val reason: String) : DecodeResult
}

object ForceDecoder {

    fun readRaw(bytes: ByteArray, offset: Int, length: Int, endianness: Endianness, signed: Boolean): Long? {
        if (length !in 1..4 || offset < 0 || offset + length > bytes.size) return null
        var value = 0L
        for (i in 0 until length) {
            val index = offset + if (endianness == Endianness.BIG) i else (length - 1 - i)
            value = (value shl 8) or (bytes[index].toLong() and 0xFF)
        }
        if (signed) {
            val bits = length * 8
            val signBit = 1L shl (bits - 1)
            if ((value and signBit) != 0L) value -= (1L shl bits)
        }
        return value
    }

    /** All-ones (0xFFFF) or the signed minimum (0x8000) are typical "no reading yet" markers. */
    fun isSentinel(bytes: ByteArray, offset: Int, length: Int, endianness: Endianness, signed: Boolean): Boolean {
        if (offset < 0 || offset + length > bytes.size) return false
        val field = bytes.copyOfRange(offset, offset + length)
        if (field.all { it == 0xFF.toByte() }) return true
        if (signed) {
            val raw = readRaw(bytes, offset, length, endianness, true) ?: return false
            return raw == -(1L shl (length * 8 - 1))
        }
        return false
    }

    fun withCompanyIdHeader(companyId: Int, payload: ByteArray): ByteArray =
        byteArrayOf((companyId and 0xFF).toByte(), ((companyId shr 8) and 0xFF).toByte()) + payload

    fun decode(payload: ByteArray, companyId: Int, config: DecoderConfig): DecodeResult {
        val source = if (config.offsetIncludesCompanyId) withCompanyIdHeader(companyId, payload) else payload
        val raw = readRaw(source, config.byteOffset, config.byteLength, config.endianness, config.signed)
            ?: return DecodeResult.Rejected(
                "Payload too short (${source.size} B) for offset ${config.byteOffset} + ${config.byteLength}",
            )
        if (config.rejectSentinels &&
            isSentinel(source, config.byteOffset, config.byteLength, config.endianness, config.signed)
        ) {
            return DecodeResult.Rejected("Sentinel/initialization value")
        }
        if (config.divisor == 0.0) return DecodeResult.Rejected("Divisor is 0")
        val gross = raw / config.divisor
        if (gross > config.maxKg || gross < config.minKg) {
            return DecodeResult.Rejected("Out of range (${"%.2f".format(java.util.Locale.US, gross)} kg)")
        }
        return DecodeResult.Ok(raw, gross, gross - config.tareKg)
    }
}

/**
 * Drops isolated single-sample spikes: a jump larger than [thresholdKg] is only accepted when the
 * following sample confirms the new level.
 */
class SpikeFilter(var thresholdKg: Double) {
    private var last: Double? = null
    private var pending: Double? = null

    fun accept(kg: Double): Boolean {
        val previous = last
        if (thresholdKg <= 0.0 || previous == null) {
            last = kg; pending = null
            return true
        }
        if (kotlin.math.abs(kg - previous) <= thresholdKg) {
            last = kg; pending = null
            return true
        }
        val candidate = pending
        if (candidate != null && kotlin.math.abs(kg - candidate) <= thresholdKg) {
            last = kg; pending = null
            return true
        }
        pending = kg
        return false
    }

    fun reset() {
        last = null; pending = null
    }
}

fun ByteArray.toHex(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }

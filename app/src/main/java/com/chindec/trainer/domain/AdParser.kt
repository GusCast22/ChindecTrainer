package com.chindec.trainer.domain

/** One AD structure of a raw BLE advertising/scan-response record. */
class AdStructure(val type: Int, val data: ByteArray)

object AdParser {
    const val TYPE_SHORT_NAME = 0x08
    const val TYPE_COMPLETE_NAME = 0x09
    const val TYPE_MANUFACTURER = 0xFF

    fun parse(record: ByteArray): List<AdStructure> {
        val out = ArrayList<AdStructure>()
        var i = 0
        while (i < record.size) {
            val len = record[i].toInt() and 0xFF
            if (len == 0) break
            if (i + 1 + len > record.size) break // truncated
            val type = record[i + 1].toInt() and 0xFF
            out.add(AdStructure(type, record.copyOfRange(i + 2, i + 1 + len)))
            i += len + 1
        }
        return out
    }

    /** Pairs of (company ID, payload WITHOUT the 2-byte company ID), like Android's ScanRecord. */
    fun manufacturerEntries(record: ByteArray): List<Pair<Int, ByteArray>> =
        parse(record).filter { it.type == TYPE_MANUFACTURER && it.data.size >= 2 }.map {
            val id = (it.data[0].toInt() and 0xFF) or ((it.data[1].toInt() and 0xFF) shl 8)
            id to it.data.copyOfRange(2, it.data.size)
        }

    fun localName(record: ByteArray): String? =
        parse(record).firstOrNull { it.type == TYPE_COMPLETE_NAME || it.type == TYPE_SHORT_NAME }
            ?.let { String(it.data, Charsets.UTF_8) }
}

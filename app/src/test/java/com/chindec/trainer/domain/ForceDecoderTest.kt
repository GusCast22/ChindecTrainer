package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForceDecoderTest {

    private fun hex(s: String): ByteArray =
        s.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    /** 16-byte WH-C06-like payload (company ID already stripped): bytes 10–11 = 0x1234 → 46.60 kg. */
    private val payload = hex("AA BB CC DD EE FF 01 02 03 04 12 34 00 00 21 00")

    @Test fun defaultDecodesBytes10And11BigEndianDividedBy100() {
        val r = ForceDecoder.decode(payload, 0x0100, DecoderConfig())
        r as DecodeResult.Ok
        assertEquals(0x1234L, r.raw)
        assertEquals(46.60, r.grossKg, 1e-9)
        assertEquals(46.60, r.netKg, 1e-9)
    }

    @Test fun littleEndianOption() {
        val r = ForceDecoder.decode(payload, 0x0100, DecoderConfig(endianness = Endianness.LITTLE)) as DecodeResult.Ok
        assertEquals(0x3412L, r.raw)
        assertEquals(133.30, r.grossKg, 1e-9)
    }

    @Test fun configurableOffsetAndDivisor() {
        val r = ForceDecoder.decode(payload, 0x0100, DecoderConfig(byteOffset = 6, divisor = 10.0)) as DecodeResult.Ok
        assertEquals(0x0102L, r.raw)
        assertEquals(25.8, r.grossKg, 1e-9)
    }

    @Test fun offsetCountingCompanyIdHeaderIsShiftedByTwo() {
        // Offset 12 on [CID lo, CID hi, payload...] is payload offset 10.
        val r = ForceDecoder.decode(payload, 0x0100, DecoderConfig(byteOffset = 12, offsetIncludesCompanyId = true)) as DecodeResult.Ok
        assertEquals(0x1234L, r.raw)
        // ...and offset 0 then reads the little-endian company ID bytes 00 01.
        val cid = ForceDecoder.decode(payload, 0x0100, DecoderConfig(byteOffset = 0, offsetIncludesCompanyId = true, divisor = 1.0)) as DecodeResult.Ok
        assertEquals(0x0001L, cid.raw)
    }

    @Test fun adParserMatchesAndroidManufacturerSemantics() {
        // Raw record: flags AD + manufacturer AD (len 0x13 = type + 2 CID + 16 payload) + name "IF_B7".
        val record = hex("02 01 06 13 FF 00 01") + payload + hex("06 09 49 46 5F 42 37")
        val entries = AdParser.manufacturerEntries(record)
        assertEquals(1, entries.size)
        assertEquals(0x0100, entries[0].first)
        assertTrue(entries[0].second.contentEquals(payload))
        assertEquals("IF_B7", AdParser.localName(record))
        val r = ForceDecoder.decode(entries[0].second, entries[0].first, DecoderConfig()) as DecodeResult.Ok
        assertEquals(46.60, r.grossKg, 1e-9)
    }

    @Test fun signedValues() {
        val neg = hex("00 00 00 00 00 00 00 00 00 00 FF 38")
        val r = ForceDecoder.decode(neg, 0x0100, DecoderConfig(signed = true)) as DecodeResult.Ok
        assertEquals(-200L, r.raw)
        assertEquals(-2.0, r.grossKg, 1e-9)
        val unsigned = ForceDecoder.decode(neg, 0x0100, DecoderConfig(maxKg = 1000.0)) as DecodeResult.Ok
        assertEquals(65336L, unsigned.raw)
    }

    @Test fun sentinelValuesRejected() {
        val ff = hex("00 00 00 00 00 00 00 00 00 00 FF FF")
        assertTrue(ForceDecoder.decode(ff, 0x0100, DecoderConfig()) is DecodeResult.Rejected)
        val minSigned = hex("00 00 00 00 00 00 00 00 00 00 80 00")
        assertTrue(ForceDecoder.decode(minSigned, 0x0100, DecoderConfig(signed = true)) is DecodeResult.Rejected)
        // With rejection disabled 0xFFFF decodes (and is then caught by the range guard unless widened).
        val r = ForceDecoder.decode(ff, 0x0100, DecoderConfig(rejectSentinels = false, maxKg = 1000.0))
        assertTrue(r is DecodeResult.Ok)
    }

    @Test fun outOfRangeAndShortPayloadRejected() {
        val big = hex("00 00 00 00 00 00 00 00 00 00 FF 00") // 652.80 kg > 330 kg limit
        val r = ForceDecoder.decode(big, 0x0100, DecoderConfig())
        assertTrue(r is DecodeResult.Rejected)
        assertEquals(RejectReason.OUT_OF_RANGE, (r as DecodeResult.Rejected).reason)
        assertEquals(652.8, r.valueKg!!, 1e-9)
        assertEquals(
            RejectReason.PAYLOAD_TOO_SHORT,
            (ForceDecoder.decode(hex("01 02 03"), 0x0100, DecoderConfig()) as DecodeResult.Rejected).reason,
        )
        assertTrue(ForceDecoder.decode(hex("01 02 03"), 0x0100, DecoderConfig()) is DecodeResult.Rejected)
        assertNull(ForceDecoder.readRaw(hex("01"), 0, 2, Endianness.BIG, false))
    }

    @Test fun tareOffsetSubtracted() {
        val r = ForceDecoder.decode(payload, 0x0100, DecoderConfig(tareKg = 1.6)) as DecodeResult.Ok
        assertEquals(46.60, r.grossKg, 1e-9)
        assertEquals(45.0, r.netKg, 1e-9)
    }

    @Test fun spikeFilterDropsIsolatedSpikesButFollowsRealSteps() {
        val f = SpikeFilter(50.0)
        assertTrue(f.accept(10.0))
        assertTrue(f.accept(30.0))
        assertFalse(f.accept(250.0)) // isolated spike
        assertTrue(f.accept(31.0))
        assertFalse(f.accept(120.0)) // big step, unconfirmed
        assertTrue(f.accept(121.0)) // confirmed new level
        assertTrue(SpikeFilter(0.0).accept(999.0))
    }

    @Test fun hexFormatting() {
        assertEquals("00 0A FF", byteArrayOf(0, 10, -1).toHex())
    }
}

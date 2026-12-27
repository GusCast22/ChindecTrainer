package com.chindec.trainer.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Per-user looks and seen badges, stored as one string each. */
class SettingsCodecTest {
    @Test fun looksRoundTrip() {
        val looks = mapOf(2L to "basalt", 1L to "granite")
        val s = SettingsCodec.encodeLooks(looks)
        assertEquals("1=granite;2=basalt", s)
        assertEquals(looks, SettingsCodec.decodeLooks(s))
    }

    @Test fun seenBadgesRoundTrip() {
        val seen = mapOf(3L to setOf("gain_5"), 1L to setOf("streak_7", "first_session"))
        val s = SettingsCodec.encodeSeen(seen)
        assertEquals("1=first_session,streak_7;3=gain_5", s)
        assertEquals(seen, SettingsCodec.decodeSeen(s))
        assertEquals("", SettingsCodec.encodeSeen(mapOf(1L to emptySet())))
    }

    @Test fun nothingOrGarbageReadsAsNothing() {
        assertEquals(emptyMap<Long, String>(), SettingsCodec.decodeLooks(null))
        assertEquals(emptyMap<Long, String>(), SettingsCodec.decodeLooks(""))
        assertEquals(mapOf(4L to "slate"), SettingsCodec.decodeLooks("x=granite;=basalt;4=slate;5=;junk"))
        assertEquals(emptyMap<Long, Set<String>>(), SettingsCodec.decodeSeen(null))
        assertEquals(mapOf(2L to setOf("a", "b")), SettingsCodec.decodeSeen("2=a,,b, ;3=;q=z"))
    }
}

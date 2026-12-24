package com.chindec.trainer.data

import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    private val gripIds = mapOf(SeedData.HALF_CRIMP to 1L, SeedData.OPEN_HAND to 2L, SeedData.THREE_FINGER to 3L)
    private val maxes = (1L..3L).flatMap { g -> listOf((g to Hand.LEFT) to 40.0, (g to Hand.RIGHT) to 44.0) }.toMap()

    private fun reps(key: String): List<PlannedRep> {
        val steps = SeedData.presetSteps(SeedData.preset(key)!!, gripIds)!!
        return RoutinePlanner.build(steps.map { it.toSpec("g") }, maxes)
    }

    @Test fun everyPresetBuildsWithASensibleDuration() {
        assertEquals(7, SeedData.presets.size)
        assertEquals(SeedData.presets.size, SeedData.presetOrder.distinct().size)
        for (p in SeedData.presets) {
            val r = reps(p.key)
            assertTrue(p.key, r.isNotEmpty())
            val minutes = RoutinePlanner.estimateDurationSec(r, 5) / 60.0
            assertTrue("${p.key} takes $minutes min", minutes in 5.0..35.0)
        }
    }

    @Test fun onlyTheWarmupPresetContainsWarmupSets() {
        for (p in SeedData.presets) {
            val hasWarmup = p.steps.any { it.setType == SetType.WARMUP }
            assertEquals(p.key, p.key == SeedData.WARMUP, hasWarmup)
        }
        assertTrue(SeedData.preset(SeedData.WARMUP)!!.steps.all { it.setType == SetType.WARMUP && it.progression == "40,60,80" })
    }

    @Test fun maxTestIsMaxEffortOnEveryGripLeftFirst() {
        val r = reps(SeedData.MAX_TEST)
        assertTrue(r.all { it.isMaxEffort })
        assertEquals(setOf(1L, 2L, 3L), r.map { it.gripId }.toSet())
        assertEquals(Hand.LEFT, r.first().hand)
        assertTrue(SeedData.preset(SeedData.MAX_TEST)!!.steps.all { it.handSequence == HandSequence.LEFT_FIRST })
    }

    /** Rest between two hand-sets of the same hand ≈ 2 min for the strength protocols. */
    @Test fun strengthPresetsRestAboutTwoMinutesPerHand() {
        for (key in listOf(SeedData.MAX_HOLDS, SeedData.STRENGTH, SeedData.MAX_TEST)) {
            val r = reps(key)
            var t = 0.0
            val start = DoubleArray(r.size)
            val end = DoubleArray(r.size)
            r.forEachIndexed { i, rep ->
                start[i] = t + if (rep.firstInSet) 5 else 0
                end[i] = start[i] + rep.rampSec + rep.holdSec
                t = end[i] + rep.restAfterSec
            }
            for (i in r.indices) {
                val j = (i + 1 until r.size).firstOrNull { r[it].hand == r[i].hand && r[it].stepIndex == r[i].stepIndex } ?: continue
                val gap = start[j] - end[i]
                assertTrue("$key gap $gap s", gap in 100.0..150.0)
            }
        }
    }

    @Test fun repeaterPresetsUseOnOffReps() {
        val inter = reps(SeedData.INTERMITTENT)
        assertEquals(6, inter.first().repsPerSet)
        assertEquals(6, inter.first().restAfterSec)
        assertEquals(10.0, inter.first().rampSec + inter.first().holdSec, 1e-9)
        val endurance = reps(SeedData.ENDURANCE)
        assertEquals(12, endurance.first().repsPerSet)
        val light = reps(SeedData.LIGHT)
        assertEquals(20, light.first().restAfterSec)
        assertTrue(light.all { it.pctHigh <= 45.0 })
    }

    @Test fun missingGripGivesNoSteps() {
        assertNull(SeedData.presetSteps(SeedData.presets.first(), emptyMap()))
    }

    @Test fun legacyDefaultTemplateIsRecognised() {
        val legacy = SeedData.legacyV1Steps(gripIds)!!
        val stored = legacy.mapIndexed { i, s -> s.copy(id = 10L + i, routineId = 5L, orderIndex = i) }
        assertTrue(sameSteps(stored, legacy))
        val edited = stored.toMutableList().also { it[0] = it[0].copy(sets = 5) }
        assertFalse(sameSteps(edited, legacy))
        assertFalse(sameSteps(legacy, SeedData.presetSteps(SeedData.preset(SeedData.STRENGTH)!!, gripIds)!!))
    }
}

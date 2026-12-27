package com.chindec.trainer.data

import com.chindec.trainer.data.SeedData.FULL_CRIMP
import com.chindec.trainer.data.SeedData.HALF_CRIMP
import com.chindec.trainer.data.SeedData.THREE_FINGER
import com.chindec.trainer.data.SeedData.TWO_IM_CRIMP
import com.chindec.trainer.data.SeedData.TWO_IM_OPEN
import com.chindec.trainer.data.SeedData.TWO_MR_CRIMP
import com.chindec.trainer.data.SeedData.TWO_MR_OPEN
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.WarmupProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    // Every built-in grip, plus the retired open hand the v1 template still refers to.
    private val gripIds = (SeedData.grips.map { it.presetKey!! } + SeedData.OPEN_HAND).mapIndexed { i, k -> k to i + 1L }.toMap()
    private val fingers = SeedData.grips.associate { gripIds.getValue(it.presetKey!!) to it.fingers }
    private val maxes = gripIds.values.flatMap { g -> listOf((g to Hand.LEFT) to 40.0, (g to Hand.RIGHT) to 44.0) }.toMap()

    private fun id(key: String) = gripIds.getValue(key)
    private fun steps(key: String) = SeedData.presetSteps(SeedData.preset(key)!!, gripIds)!!
    private fun reps(key: String, warmup: Boolean = false): List<PlannedRep> {
        val specs = steps(key).map { it.toSpec("g") }
        val all = if (warmup) WarmupProtocol.steps(specs) { fingers[it] } + specs else specs
        return WarmupProtocol.withTransition(RoutinePlanner.build(all, maxes))
    }

    /** Start/end of each pull with a 5 s countdown before each hand's set. */
    private fun timeline(r: List<PlannedRep>): Pair<DoubleArray, DoubleArray> {
        var t = 0.0
        val start = DoubleArray(r.size)
        val end = DoubleArray(r.size)
        r.forEachIndexed { i, rep ->
            start[i] = t + if (rep.firstInSet) 5 else 0
            end[i] = start[i] + rep.rampSec + rep.holdSec
            t = end[i] + rep.restAfterSec
        }
        return start to end
    }

    /** Rest between consecutive pulls of the same hand (within a step unless [acrossSteps]). */
    private fun sameHandGaps(r: List<PlannedRep>, acrossSteps: Boolean = false): List<Double> {
        val (start, end) = timeline(r)
        return r.indices.mapNotNull { i ->
            val j = (i + 1 until r.size).firstOrNull { r[it].hand == r[i].hand && (acrossSteps || r[it].stepIndex == r[i].stepIndex) }
            j?.let { start[it] - end[i] }
        }
    }

    @Test fun sevenBuiltInGrips() {
        assertEquals(
            listOf(HALF_CRIMP, FULL_CRIMP, THREE_FINGER, TWO_IM_OPEN, TWO_MR_OPEN, TWO_IM_CRIMP, TWO_MR_CRIMP),
            SeedData.grips.map { it.presetKey },
        )
        assertEquals(listOf(4, 4, 3, 2, 2, 2, 2), SeedData.grips.map { it.fingers })
        assertEquals((0..6).toList(), SeedData.grips.map { it.sortOrder })
        assertTrue(SeedData.grips.all { it.isPreset && !it.archived && it.edgeMm == 20 })
        assertTrue(SeedData.grips.none { it.presetKey == SeedData.OPEN_HAND })
        assertEquals(SeedData.TWO_FINGER_GRIPS, SeedData.grips.filter { it.fingers == 2 }.map { it.presetKey })
    }

    @Test fun everyPresetBuildsWithASensibleDuration() {
        assertEquals(9, SeedData.presets.size)
        assertEquals(SeedData.presets.size, SeedData.presetOrder.distinct().size)
        for (p in SeedData.presets) {
            for (warmup in listOf(false, true)) {
                val r = reps(p.key, warmup)
                assertTrue(p.key, r.isNotEmpty())
                val minutes = RoutinePlanner.estimateDurationSec(r, 5) / 60.0
                assertTrue("${p.key} (warm-up: $warmup) takes $minutes min", minutes in 5.0..35.0)
            }
        }
    }

    @Test fun presetsLeaveTheWarmupToTheRunner() {
        val training = SeedData.presets.filter { it.key != SeedData.WARMUP }
        assertEquals(SeedData.presets.size - 1, training.size)
        for (p in training) assertTrue(p.key, p.steps.none { it.setType == SetType.WARMUP })
        assertNull(SeedData.preset(SeedData.RETIRED_WARMUP))
        // On by default everywhere except the 40 % holds, which are their own warm-up.
        for (p in training) {
            assertEquals(p.key, p.key != SeedData.LIGHT, WarmupProtocol.recommended(steps(p.key).map { it.toSpec("g") }))
        }
    }

    /** The standalone warm-up is the runner's own warm-up on the main grips, first in the list. */
    @Test fun standaloneWarmupIsTheRunnersWarmupOnTheMainGrips() {
        assertEquals(SeedData.WARMUP, SeedData.presetOrder.first())
        val specs = steps(SeedData.WARMUP).map { it.toSpec("g") }
        assertTrue(specs.all { it.setType == SetType.WARMUP })
        assertFalse("no second warm-up in front of it", WarmupProtocol.recommended(specs))
        assertEquals(SeedData.WARMUP_GRIPS.map(::id), specs.map { it.gripId })
        assertEquals(SeedData.MAIN_GRIPS.toSet(), SeedData.WARMUP_GRIPS.toSet())
        val runner = WarmupProtocol.steps(steps(SeedData.STRENGTH).map { it.toSpec("g") }) { fingers[it] }.associateBy { it.gripId }
        for (s in specs) assertEquals(runner.getValue(s.gripId), s)
        val r = reps(SeedData.WARMUP)
        assertEquals(3 * 3 * 2, r.size)
        val minutes = RoutinePlanner.estimateDurationSec(r, 5) / 60.0
        assertTrue("$minutes min", minutes in 6.0..8.0)
        // Its top pulls leave each grip warm; the 40 and 60 % ones don't.
        assertEquals(SeedData.WARMUP_GRIPS.size * 2, r.count { WarmupProtocol.warms(it) })
        assertTrue(r.filter { WarmupProtocol.warms(it) }.all { it.setNumber == 3 })
    }

    @Test fun maxTestsAreMaxEffortLeftFirst() {
        val main = reps(SeedData.MAX_TEST)
        assertTrue(main.all { it.isMaxEffort })
        assertEquals(SeedData.MAIN_GRIPS.map(::id).toSet(), main.map { it.gripId }.toSet())
        assertEquals(Hand.LEFT, main.first().hand)
        val two = reps(SeedData.MAX_TEST_TWO)
        assertTrue(two.all { it.isMaxEffort })
        assertEquals(SeedData.TWO_FINGER_GRIPS.map(::id).toSet(), two.map { it.gripId }.toSet())
        for (k in listOf(SeedData.MAX_TEST, SeedData.MAX_TEST_TWO)) {
            assertTrue(k, SeedData.preset(k)!!.steps.all { it.handSequence == HandSequence.LEFT_FIRST && it.sets == 2 })
        }
    }

    /** Rest between two pulls of the same hand ≈ 2 min for the max and strength protocols. */
    @Test fun strengthPresetsRestAboutTwoMinutesPerHand() {
        for (key in listOf(SeedData.MAX_HOLDS, SeedData.STRENGTH, SeedData.STRENGTH_TWO, SeedData.MAX_TEST, SeedData.MAX_TEST_TWO)) {
            val gaps = sameHandGaps(reps(key))
            assertTrue(key, gaps.isNotEmpty())
            gaps.forEach { assertTrue("$key gap $it s", it in 100.0..150.0) }
        }
    }

    /**
     * One hand's set, straight into the other hand's (only the countdown between), then one rest
     * for both: every built-in routine but the 40 % holds, which alternate pull by pull.
     */
    @Test fun handsGoBackToBackThenRestTogether() {
        for (p in SeedData.presets.filter { it.key != SeedData.LIGHT }) {
            for (warmup in listOf(false, true)) {
                val r = reps(p.key, warmup)
                r.zipWithNext().forEach { (a, b) ->
                    if (a.repNumber < a.repsPerSet) return@forEach // on / off reps inside a set
                    val sameSet = a.stepIndex == b.stepIndex && a.setNumber == b.setNumber
                    if (sameSet) {
                        assertTrue("${p.key}: ${a.hand} then ${b.hand}", a.hand != b.hand)
                        assertEquals("${p.key}: no rest between hands", 0, a.restAfterSec)
                        assertTrue("${p.key}: countdown before the second hand", b.firstInSet)
                    } else {
                        assertTrue("${p.key}: rest after both hands", a.restAfterSec > 0)
                    }
                }
            }
        }
    }

    /** Two-finger grips: fewer sets and no more intensity than 3–4 finger work; crimps lighter than open. */
    @Test fun twoFingerAndCrimpWorkGetLessVolumeAndLoad() {
        for (p in SeedData.presets) {
            val work = steps(p.key).filter { it.setType == SetType.WORK.name }
            val two = work.filter { fingers[it.gripId] == 2 }
            val more = work.filter { fingers[it.gripId] != 2 }
            assertTrue(p.key, two.all { it.sets <= 2 && it.targetPctHigh <= 80.0 })
            if (two.isNotEmpty() && more.isNotEmpty()) {
                assertTrue(p.key, two.maxOf { it.sets } < more.minOf { it.sets })
                assertTrue(p.key, two.maxOf { it.targetPctHigh } <= more.minOf { it.targetPctHigh })
            }
        }
        val s2 = steps(SeedData.STRENGTH_TWO)
        val crimp = s2.filter { it.gripId == id(TWO_IM_CRIMP) || it.gripId == id(TWO_MR_CRIMP) }
        val open = s2.filter { it.gripId == id(TWO_IM_OPEN) || it.gripId == id(TWO_MR_OPEN) }
        assertEquals(2, crimp.size)
        assertEquals(2, open.size)
        assertTrue(crimp.maxOf { it.targetPctHigh } < open.minOf { it.targetPctHigh })
        for (k in listOf(SeedData.MAX_HOLDS, SeedData.STRENGTH)) {
            val st = steps(k)
            val hc = st.single { it.gripId == id(HALF_CRIMP) }
            val fc = st.single { it.gripId == id(FULL_CRIMP) }
            assertTrue(k, fc.sets < hc.sets && fc.targetPctHigh < hc.targetPctHigh)
        }
    }

    @Test fun repeaterPresetsUseOnOffReps() {
        val inter = reps(SeedData.INTERMITTENT)
        assertEquals(6, inter.first().repsPerSet)
        assertEquals(6, inter.first().restAfterSec)
        assertEquals(10.0, inter.first().rampSec + inter.first().holdSec, 1e-9)
        assertEquals(setOf(id(HALF_CRIMP)), inter.map { it.gripId }.toSet())
        val endurance = reps(SeedData.ENDURANCE)
        assertEquals(12, endurance.first().repsPerSet)
        assertEquals(setOf(id(HALF_CRIMP), id(THREE_FINGER)), endurance.map { it.gripId }.toSet())
    }

    /** Abrahangs-style: hands alternate pull by pull, ~10 s on / ~20 s off per hand, 6 vs 2 pulls per grip. */
    @Test fun lightHoldsAlternateHandsTenOnTwentyOff() {
        val r = reps(SeedData.LIGHT)
        assertTrue(r.all { it.pctHigh <= 45.0 && it.restAfterSec == 0 && it.firstInSet })
        assertTrue(r.zipWithNext().all { (a, b) -> a.hand != b.hand })
        val gaps = sameHandGaps(r, acrossSteps = true)
        assertTrue(gaps.isNotEmpty())
        gaps.forEach { assertTrue("off $it s", it in 18.0..25.0) }
        val perGrip = r.filter { it.hand == Hand.LEFT }.groupingBy { it.gripId }.eachCount()
        assertEquals(6, perGrip[id(HALF_CRIMP)])
        assertEquals(6, perGrip[id(THREE_FINGER)])
        SeedData.TWO_FINGER_GRIPS.forEach { assertEquals(it, 2, perGrip[id(it)]) }
    }

    @Test fun warmupRampsEachGripOnceBeforeTheWork() {
        val r = reps(SeedData.STRENGTH, warmup = true)
        val warm = r.filter { it.setType == SetType.WARMUP }
        assertEquals(3 * 3 * 2, warm.size)
        assertTrue(r.take(warm.size).all { it.setType == SetType.WARMUP })
        assertEquals(steps(SeedData.STRENGTH).map { it.gripId }.distinct(), warm.map { it.gripId }.distinct())
        val leftHc = warm.filter { it.hand == Hand.LEFT && it.gripId == id(HALF_CRIMP) }
        assertEquals(listOf(40.0, 60.0, 80.0), leftHc.map { (it.pctLow + it.pctHigh) / 2 })
        assertEquals(WarmupProtocol.TRANSITION_SEC, warm.last().restAfterSec)
        assertEquals(16.0, leftHc.first().targetMidKg!!, 1e-9) // 40 % of the 40 kg left-hand max
    }

    @Test fun twoFingerWarmupIsShorterAndLighter() {
        val warm = reps(SeedData.STRENGTH_TWO, warmup = true).filter { it.setType == SetType.WARMUP }
        assertEquals(4 * 2 * 2, warm.size)
        assertTrue(warm.all { it.pctHigh <= 72.5 })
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

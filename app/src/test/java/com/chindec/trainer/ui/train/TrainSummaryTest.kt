package com.chindec.trainer.ui.train

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.domain.BaselineSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Routine cards show what pressing play runs: the default warm-up included. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class TrainSummaryTest {
    private val grips = SeedData.grips.mapIndexed { i, g -> g.copy(id = i + 1L) }
    private val gripIds = grips.associate { it.presetKey!! to it.id }
    private val routines = SeedData.presets.mapIndexed { i, p -> RoutineEntity(id = i + 1L, name = p.name, isPreset = true, presetKey = p.key) }
    private val steps = SeedData.presets.flatMapIndexed { i, p -> SeedData.presetSteps(p, gripIds)!!.map { it.copy(routineId = i + 1L) } }

    private fun card(key: String, withGrips: Boolean = true): RoutineSummary =
        summarize(routines, steps, BaselineSet(), 5, if (withGrips) grips else null).single { it.routine.presetKey == key }

    @Test fun cardsCountTheDefaultWarmup() {
        val bare = card(SeedData.MAX_TEST, withGrips = false)
        val test = card(SeedData.MAX_TEST)
        // 3 grips × 2 hands × 2 attempts, plus 3 warm-up pulls per grip and hand.
        assertEquals(12, bare.pulls)
        assertEquals(12 + 18, test.pulls)
        assertTrue("${test.minutes} vs ${bare.minutes} min", test.minutes >= bare.minutes + 5)
        assertTrue(test.maxEffort)
        // Two-finger grips warm up with 2 pulls per hand.
        assertEquals(16 + 16, card(SeedData.STRENGTH_TWO).pulls)
        // The light holds go without.
        assertEquals(card(SeedData.LIGHT, withGrips = false).pulls, card(SeedData.LIGHT).pulls)
    }

    @Test fun cardsLeaveWarmGripsOutOfTheWarmup() {
        val hc = gripIds.getValue(SeedData.HALF_CRIMP)
        val fc = gripIds.getValue(SeedData.FULL_CRIMP)
        val tf = gripIds.getValue(SeedData.THREE_FINGER)
        fun strength(warm: Set<Long>) =
            summarize(routines, steps, BaselineSet(), 5, grips, warm).single { it.routine.presetKey == SeedData.STRENGTH }.pulls
        val bare = card(SeedData.STRENGTH, withGrips = false).pulls
        assertEquals(bare + 3 * 3 * 2, strength(emptySet()))
        assertEquals(bare + 3 * 2, strength(setOf(hc, fc)))
        assertEquals(bare, strength(setOf(hc, fc, tf)))
    }

    @Test fun theWarmupCardIsAllWarmup() {
        val w = card(SeedData.WARMUP)
        assertTrue(w.warmup)
        assertEquals(3 * 3 * 2, w.pulls)
        assertEquals(card(SeedData.WARMUP, withGrips = false).pulls, w.pulls)
        assertEquals(40.0, w.lowPct, 1e-9)
        assertEquals(80.0, w.highPct, 1e-9)
        assertEquals(7, w.minutes)
    }

    @Test fun builtInRoutinesSkipSwitchedOffGrips() {
        val active = grips.filter { it.presetKey != SeedData.TWO_MR_CRIMP }
        val light = summarize(routines, steps, BaselineSet(), 5, active).single { it.routine.presetKey == SeedData.LIGHT }
        assertEquals(card(SeedData.LIGHT).pulls - 4, light.pulls)
        assertEquals(card(SeedData.LIGHT).grips - 1, light.grips)
    }
}

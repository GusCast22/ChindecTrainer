package com.chindec.trainer.ui.train

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chindec.trainer.AppContainer
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.toReportPull
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.Kpi
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.WarmupProtocol
import com.chindec.trainer.ui.components.presetDescRes
import com.chindec.trainer.ui.components.presetTitleRes
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.abs

/**
 * Drives the real runner (database, presets, view model, clock) through every built-in routine,
 * with and without maxes, the way a user would: open, start, pull, save.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RunnerFlowTest {
    private lateinit var app: Application
    private lateinit var c: AppContainer
    private val stores = ArrayList<ViewModelStore>()
    private val looper get() = shadowOf(Looper.getMainLooper())
    private val tests = setOf(SeedData.MAX_TEST, SeedData.MAX_TEST_TWO)

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        c = AppContainer(app)
        waitUntil("the first profile and the presets") {
            c.activeProfile.value != null && presetIds().size == SeedData.presets.size && gripIds().size >= SeedData.grips.size
        }
    }

    @After fun tearDown() {
        stores.forEach { it.clear() }
        looper.idle()
        // The settings store outlives the test: forget the badges it saw and the offer it made.
        runBlocking { c.settings.update { it.copy(seenBadges = emptyMap(), looks = emptyMap(), askedNotifications = false) } }
        c.appScope.cancel()
    }

    // ------------------------------------------------------------------ helpers

    private fun waitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond()) {
            if (System.currentTimeMillis() > end) fail("timed out waiting for $what")
            looper.idle()
            Thread.sleep(5)
        }
    }

    private fun presetIds(): Map<String, Long> = runBlocking {
        c.repo.observeRoutines().first().filter { it.isPreset && it.presetKey != null }.associate { it.presetKey!! to it.id }
    }

    private fun gripIds(): Map<String, Long> = runBlocking { c.repo.allGrips() }.mapNotNull { g -> g.presetKey?.let { it to g.id } }.toMap()

    private fun open(routineId: Long? = null, testGripId: Long? = null): RunnerViewModel {
        val store = ViewModelStore().also { stores += it }
        val vm = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = RunnerViewModel(c, routineId, testGripId) as T
            },
        )[RunnerViewModel::class.java]
        waitUntil("the runner to load") { !vm.state.value.loading }
        return vm
    }

    /** Left 40 kg / right 44 kg on max efforts, the middle of the target otherwise (20 kg without one). */
    private fun defaultKg(rep: PlannedRep): Double =
        rep.targetMidKg ?: if (rep.isMaxEffort) (if (rep.hand == Hand.LEFT) 40.0 else 44.0) else 20.0

    /** Runs the session to the summary, pulling during every ramp and hold. */
    private fun runToEnd(vm: RunnerViewModel, skipRests: Boolean, kg: (PlannedRep) -> Double = ::defaultKg) {
        vm.start()
        var ticks = 0
        while (vm.state.value.phase != RunPhase.DONE) {
            val st = vm.state.value
            when (st.phase) {
                RunPhase.REST -> if (skipRests) vm.skip()
                RunPhase.RAMP, RunPhase.HOLD -> c.force.emitForTest(ForceSample(SystemClock.elapsedRealtime(), kg(st.current!!)))
                else -> Unit
            }
            looper.idleFor(Duration.ofMillis(100))
            if (++ticks > 60_000) fail("runner stuck in ${vm.state.value.phase} at pull ${vm.state.value.index}")
        }
    }

    private class Saved(val session: SessionEntity, val pulls: List<PullEntity>)

    private fun save(vm: RunnerViewModel): Saved {
        val profileId = c.activeProfile.value!!.id
        val before = runBlocking { c.repo.observeSessions(profileId).first() }.map { it.id }.toSet()
        vm.save(Freshness.FRESH, PainStatus.GREEN, "")
        waitUntil("the session to be saved") { vm.state.value.finished || vm.state.value.rewards != null }
        // What it earned shows first; Done closes the runner.
        if (!vm.state.value.finished) {
            vm.closeRewards()
            waitUntil("the runner to close") { vm.state.value.finished }
        }
        val session = runBlocking { c.repo.observeSessions(profileId).first() }.single { it.id !in before }
        return Saved(session, runBlocking { c.repo.pulls(session.id) })
    }

    // ------------------------------------------------------------------ tests

    /** The v2 crash: opening a routine whose description has a "%" killed the app. */
    @Test fun everyRoutineOpensWithItsLocalizedTexts() {
        for ((key, id) in presetIds()) {
            val st = open(routineId = id).state.value
            assertFalse(key, st.notFound)
            assertEquals(key, app.getString(presetTitleRes(key)!!), st.title)
            assertEquals(key, app.getString(presetDescRes(key)!!), st.description)
            assertTrue(key, st.reps.isNotEmpty())
        }
    }

    @Config(qualifiers = "es")
    @Test fun everyRoutineOpensInSpanish() {
        everyRoutineOpensWithItsLocalizedTexts()
        val holds = open(routineId = presetIds().getValue(SeedData.MAX_HOLDS)).state.value
        assertTrue(holds.description, holds.description.contains("85–90 %"))
    }

    @Test fun everyRoutineRunsAndSavesWithoutMaxes() {
        assertTrue(c.baselines.value.maxes.isEmpty())
        val ids = presetIds()
        // Routines first: once a max test is saved there are maxes to scale to.
        for (key in SeedData.presetOrder.filter { it !in tests } + SeedData.presetOrder.filter { it in tests }) {
            // Each one on a fresh day: no grip is warm from the routine before.
            c.warmGrips.clear()
            val vm = open(routineId = ids.getValue(key))
            val st = vm.state.value
            val standalone = key == SeedData.WARMUP
            assertEquals(key, !standalone, st.warmupAvailable)
            assertEquals(key, key != SeedData.LIGHT && !standalone, st.includeWarmup)
            assertEquals(key, st.includeWarmup || standalone, st.reps.first().setType == SetType.WARMUP)
            assertEquals(key, key in tests, st.isTestOnly)
            // Nothing to scale to yet: routines say so, max tests and the warm-up don't need it.
            assertEquals(key, key !in tests && !standalone, st.missingMax.isNotEmpty())
            assertTrue(key, st.reps.filter { !it.isMaxEffort }.all { it.targetLowKg == null })

            runToEnd(vm, skipRests = true)
            val done = vm.state.value
            assertEquals(key, st.reps.size, done.results.size)
            assertTrue(key, done.results.none { it.skipped })
            val saved = save(vm)
            assertEquals(key, st.reps.size, saved.pulls.size)
            assertEquals(key, (if (key in tests) SessionType.TEST else SessionType.ROUTINE).name, saved.session.type)
            assertEquals(key, ids.getValue(key), saved.session.routineId)
        }
    }

    @Test fun maxTestsSetTheMaxesEveryRoutineScalesTo() {
        val ids = presetIds()
        val grips = gripIds()
        for (key in listOf(SeedData.MAX_TEST, SeedData.MAX_TEST_TWO)) {
            val vm = open(routineId = ids.getValue(key))
            runToEnd(vm, skipRests = true)
            val saved = save(vm)
            assertEquals(SessionType.TEST.name, saved.session.type)
            assertTrue(saved.pulls.any { it.setType == SetType.WARMUP.name })
        }
        // 7 grips × 2 hands, from the TEST pulls only (warm-up pulls were lighter).
        waitUntil("the new maxes") { c.baselines.value.maxes.size == SeedData.grips.size * 2 }
        val hc = grips.getValue(SeedData.HALF_CRIMP)
        assertEquals(40.0, c.baselines.value.maxes.getValue(hc to Hand.LEFT), 1e-9)
        assertEquals(44.0, c.baselines.value.maxes.getValue(hc to Hand.RIGHT), 1e-9)

        val holds = open(routineId = ids.getValue(SeedData.MAX_HOLDS))
        val st = holds.state.value
        assertTrue(st.missingMax.isEmpty())
        val work = st.reps.filter { it.setType == SetType.WORK && it.gripId == hc }
        assertTrue(work.isNotEmpty())
        for (rep in work) {
            val max = if (rep.hand == Hand.LEFT) 40.0 else 44.0
            assertEquals(max * 0.85, rep.targetLowKg!!, 1e-9)
            assertEquals(max * 0.90, rep.targetHighKg!!, 1e-9)
        }
        // A lighter day scales every target, warm-up included.
        holds.setLoadFactor(0.9)
        looper.idle()
        val lighter = holds.state.value.reps.first { it.setType == SetType.WORK && it.gripId == hc && it.hand == Hand.LEFT }
        assertEquals(40.0 * 0.85 * 0.9, lighter.targetLowKg!!, 1e-9)
        // 1 kg over every target, wobbling ±0.5 kg: what the holds say, live and once saved.
        var flip = false
        runToEnd(holds, skipRests = true) { rep ->
            flip = !flip
            defaultKg(rep) + 1.0 + if (flip) 0.5 else -0.5
        }
        val kept = holds.state.value.results.filter { it.kept }
        val pulled = kept.filter { it.rep.setType == SetType.WORK }
        assertTrue(pulled.isNotEmpty())
        for (r in pulled) {
            val a = r.accuracy!!
            assertEquals(1.0, a.biasKg, 0.1)
            assertEquals(0.5, a.wobbleKg, 0.05)
        }
        val saved = save(holds)
        assertEquals(st.reps.size, saved.pulls.size)
        val live = SessionAnalysis.kpis(kept.map { it.toReportPull() }).accuracy!!
        val stored = SessionAnalysis.kpis(saved.pulls.sortedBy { it.timestamp }.map { it.toReportPull(saved.session.loadFactor) }).accuracy!!
        assertEquals(live.holds, stored.holds)
        assertEquals(live.accuracyPct, stored.accuracyPct, 1e-6)
        assertEquals(live.biasKg, stored.biasKg, 1e-6)
    }

    /** No skipping: real rests, countdowns and the warm-up transition, timed like the plan says. */
    @Test fun singleGripTestRunsOnTheClockLikeThePlan() {
        val hc = gripIds().getValue(SeedData.HALF_CRIMP)
        val vm = open(testGripId = hc)
        val st = vm.state.value
        assertTrue(st.includeWarmup)
        assertTrue(st.isTestOnly)
        assertEquals(3 * 2 + 2 * 2, st.reps.size)
        assertEquals(WarmupProtocol.TRANSITION_SEC, st.reps[5].restAfterSec)
        val startedAt = SystemClock.elapsedRealtime()
        runToEnd(vm, skipRests = false)
        val tookSec = (SystemClock.elapsedRealtime() - startedAt) / 1000.0
        assertTrue("took $tookSec s, planned ${st.estimatedSec} s", abs(tookSec - st.estimatedSec) <= 10)
        val saved = save(vm)
        assertEquals(SessionType.TEST.name, saved.session.type)
        assertEquals(4, saved.pulls.count { it.setType == SetType.TEST.name })
    }

    @Test fun warmupSwitchAndSwitchedOffGrips() {
        val ids = presetIds()
        val strength = open(routineId = ids.getValue(SeedData.STRENGTH))
        val with = strength.state.value
        assertTrue(with.includeWarmup)
        assertEquals(3 * 3 * 2, with.reps.count { it.setType == SetType.WARMUP })
        assertEquals(with.warmupPulls, with.reps.count { it.setType == SetType.WARMUP })
        strength.setWarmup(false)
        val without = strength.state.value
        assertTrue(without.reps.none { it.setType == SetType.WARMUP })
        assertEquals(with.warmupSec, with.estimatedSec - without.estimatedSec)

        // The 40 % holds don't warm up by default.
        val light = open(routineId = ids.getValue(SeedData.LIGHT)).state.value
        assertTrue(light.warmupAvailable)
        assertFalse(light.includeWarmup)

        // A grip switched off in Settings is skipped by built-in routines, kept by the user's own.
        val mrCrimp = gripIds().getValue(SeedData.TWO_MR_CRIMP)
        val grip = runBlocking { c.repo.grip(mrCrimp)!! }
        runBlocking { c.repo.updateGrip(grip.copy(archived = true)) }
        val copyId = runBlocking { c.repo.duplicateRoutine(ids.getValue(SeedData.LIGHT), "Mine", "") }!!
        val lightNow = open(routineId = ids.getValue(SeedData.LIGHT)).state.value
        assertTrue(lightNow.reps.none { it.gripId == mrCrimp })
        assertEquals(light.reps.size - 4, lightNow.reps.size)
        val mine = open(routineId = copyId).state.value
        assertEquals(light.reps.size, mine.reps.size)
    }

    /** The standalone warm-up, then a session: no second warm-up on the grips it warmed. */
    @Test fun theWarmupRoutineKeepsTheMainGripsWarmForHalfAnHour() {
        val ids = presetIds()
        val warmup = open(routineId = ids.getValue(SeedData.WARMUP))
        val w = warmup.state.value
        assertFalse(w.warmupAvailable)
        assertEquals(3 * 3 * 2, w.reps.size)
        assertTrue(w.reps.all { it.setType == SetType.WARMUP })
        runToEnd(warmup, skipRests = true)
        assertEquals(SessionType.ROUTINE.name, save(warmup).session.type)

        val strength = open(routineId = ids.getValue(SeedData.STRENGTH))
        val st = strength.state.value
        assertTrue(st.warmupAvailable)
        assertTrue(st.allWarm)
        assertEquals(3, st.warmGrips)
        assertFalse(st.includeWarmup)
        assertTrue(st.reps.none { it.setType == SetType.WARMUP })
        // It can still be switched on, and then warms up every grip again.
        strength.setWarmup(true)
        assertEquals(3 * 3 * 2, strength.state.value.reps.count { it.setType == SetType.WARMUP })

        // The two-finger grips were not part of it.
        val two = open(routineId = ids.getValue(SeedData.STRENGTH_TWO)).state.value
        assertTrue(two.includeWarmup)
        assertFalse(two.allWarm)
        assertEquals(0, two.warmGrips)
        assertEquals(4 * 2 * 2, two.reps.count { it.setType == SetType.WARMUP })

        // Half an hour later the fingers have cooled down.
        looper.idleFor(Duration.ofMinutes(31))
        val later = open(routineId = ids.getValue(SeedData.STRENGTH)).state.value
        assertTrue(later.includeWarmup)
        assertFalse(later.allWarm)
        assertEquals(3 * 3 * 2, later.reps.count { it.setType == SetType.WARMUP })
    }

    /** A session warms its grips for the next one: only the new grip gets a warm-up. */
    @Test fun aSessionLeavesItsGripsWarmForTheNext() {
        val ids = presetIds()
        val grips = gripIds()
        runToEnd(open(routineId = ids.getValue(SeedData.MAX_HOLDS)), skipRests = true)
        val st = open(routineId = ids.getValue(SeedData.STRENGTH)).state.value
        assertTrue(st.includeWarmup)
        assertFalse(st.allWarm)
        assertEquals(2, st.warmGrips)
        val warm = st.reps.filter { it.setType == SetType.WARMUP }
        assertEquals(setOf(grips.getValue(SeedData.THREE_FINGER)), warm.map { it.gripId }.toSet())
        assertEquals(3 * 2, warm.size)
        assertEquals(st.warmupPulls, warm.size)
        // Another user's fingers are not warm: switching user on the plan screen re-plans the warm-up.
        val vm = open(routineId = ids.getValue(SeedData.STRENGTH))
        val firstUser = c.activeProfile.value!!.id
        val sam = runBlocking { c.repo.addProfile("Sam", 60.0) }
        try {
            // The settings store outlives the test: put the user back afterwards.
            runBlocking { c.settings.update { it.copy(activeProfileId = sam) } }
            waitUntil("the plan for the other user") { vm.state.value.profileName == "Sam" && vm.state.value.warmGrips == 0 }
            assertTrue(vm.state.value.includeWarmup)
            assertEquals(3 * 3 * 2, vm.state.value.reps.count { it.setType == SetType.WARMUP })
        } finally {
            runBlocking { c.settings.update { it.copy(activeProfileId = firstUser) } }
        }
    }

    /** Saving shows what the session earned; the same day again moves no streak but shows new records. */
    @Test fun savingShowsTheStreakBadgesAndRecordsItEarned() {
        val ids = presetIds()
        val profileId = c.activeProfile.value!!.id
        runBlocking { c.settings.update { it.copy(seenBadges = emptyMap(), askedNotifications = false) } }
        c.notificationsAllowed.value = false
        val vm = open(routineId = ids.getValue(SeedData.MAX_TEST))
        runToEnd(vm, skipRests = true)
        vm.save(Freshness.FRESH, PainStatus.GREEN, "")
        waitUntil("the rewards") { vm.state.value.rewards != null }
        val first = vm.state.value.rewards!!
        assertFalse("the runner stays on the rewards until Done", vm.state.value.finished)
        assertTrue(first.streakKept)
        assertTrue(first.streakStarted)
        assertEquals(1, first.after.streak.days)
        assertTrue(first.after.streak.trainedToday)
        assertTrue(first.newBadges.toString(), first.newBadges.containsAll(listOf(Badge.FIRST_SESSION, Badge.FIRST_TEST, Badge.MAIN_GRIPS)))
        assertEquals(SeedData.MAIN_GRIPS.size * 2, first.newRecords.size)
        assertTrue(first.newRecords.all { it.previousKg == null })
        assertTrue("reminders are offered while notifications are off", first.askReminders)
        // What it showed counts as seen, and the offer is made once.
        waitUntil("the badges to count as seen") {
            val s = c.settings.settings.value
            s.askedNotifications && s.seenBadges[profileId].orEmpty().containsAll(first.newBadges.map { it.key })
        }
        vm.closeRewards()
        waitUntil("the runner to close") { vm.state.value.finished }

        // Later that day, 2 kg more with the left hand: new records, same streak, nothing shown twice.
        val again = open(routineId = ids.getValue(SeedData.MAX_TEST))
        runToEnd(again, skipRests = true) { rep -> if (rep.isMaxEffort && rep.hand == Hand.LEFT) 42.0 else defaultKg(rep) }
        again.save(Freshness.FRESH, PainStatus.GREEN, "")
        waitUntil("the rewards") { again.state.value.rewards != null }
        val second = again.state.value.rewards!!
        assertFalse(second.streakKept)
        assertFalse(second.streakStarted)
        assertEquals(1, second.after.streak.days)
        assertFalse(second.askReminders)
        assertEquals(SeedData.MAIN_GRIPS.size, second.newRecords.size)
        assertTrue(second.newRecords.all { it.hand == Hand.LEFT && it.kg == 42.0 && it.previousKg == 40.0 })
        assertTrue(second.newBadges.none { it in first.newBadges })
        again.closeRewards()
        waitUntil("the runner to close") { again.state.value.finished }
    }

    /** Both hands back to back: the first hand's set goes straight to the second, then one rest. */
    @Test fun handsGoBackToBackThenRest() {
        val vm = open(routineId = presetIds().getValue(SeedData.MAX_HOLDS))
        vm.setWarmup(false)
        val reps = vm.state.value.reps
        assertEquals(Hand.LEFT, reps[0].hand)
        assertEquals(Hand.RIGHT, reps[1].hand)
        assertEquals(0, reps[0].restAfterSec)
        assertTrue(reps[1].restAfterSec >= 90)
        vm.start()
        var sawRestAfterFirst = false
        var ticks = 0
        while (vm.state.value.index < 2) {
            val st = vm.state.value
            when (st.phase) {
                RunPhase.REST -> {
                    if (st.index == 0) sawRestAfterFirst = true
                    vm.skip()
                }
                RunPhase.RAMP, RunPhase.HOLD -> c.force.emitForTest(ForceSample(SystemClock.elapsedRealtime(), defaultKg(st.current!!)))
                else -> Unit
            }
            looper.idleFor(Duration.ofMillis(100))
            if (++ticks > 10_000) fail("runner stuck in ${vm.state.value.phase} at pull ${vm.state.value.index}")
        }
        assertFalse("no rest between the two hands", sawRestAfterFirst)
        assertEquals(2, vm.state.value.results.size)
    }

    @Test fun unknownRoutineOrGripShowsNotFound() {
        assertTrue(open(routineId = 999_999L).state.value.notFound)
        assertTrue(open(testGripId = 999_999L).state.value.notFound)
    }

    /**
     * The summary reads the session the way it is saved (the report and Progress agree), and the
     * next time on the routine it compares with this one.
     */
    @Test fun theSummaryMatchesTheSavedSessionAndComparesWithTheLastOne() {
        val routineId = presetIds().getValue(SeedData.STRENGTH)
        val first = open(routineId = routineId)
        runToEnd(first, skipRests = true)
        waitUntil("the earlier sessions") { first.state.value.past != null }
        val st1 = first.state.value
        val live = st1.results.filter { it.kept }.map { it.toReportPull() }
        assertNull("nothing earlier on this routine", SessionAnalysis.history(live, st1.routineId, Long.MAX_VALUE, st1.past!!))
        val saved = save(first)
        val stored = saved.pulls.sortedBy { it.timestamp }.map { it.toReportPull(saved.session.loadFactor) }
        val a = SessionAnalysis.kpis(live)
        val b = SessionAnalysis.kpis(stored)
        assertEquals(a.pulls, b.pulls)
        assertEquals(a.tutSec, b.tutSec, 1e-6)
        assertEquals(a.loadKgS, b.loadKgS, a.loadKgS * 0.005)
        assertEquals(a.forceKg!!, b.forceKg!!, 1e-6)
        assertNull("no max, so no target to match", b.accuracy)
        assertEquals(SessionAnalysis.report(live).grips.map { it.gripId }, SessionAnalysis.report(stored).grips.map { it.gripId })

        val second = open(routineId = routineId)
        runToEnd(second, skipRests = true) { defaultKg(it) + 1.0 }
        waitUntil("the earlier sessions") { second.state.value.past != null }
        val st2 = second.state.value
        val now = st2.results.filter { it.kept }.map { it.toReportPull() }
        val h = SessionAnalysis.history(now, st2.routineId, Long.MAX_VALUE, st2.past!!)
        assertNotNull("the first session to compare with", h)
        assertEquals(1, h!!.earlier)
        assertEquals(1.0, h.delta(Kpi.FORCE, SessionAnalysis.kpis(now))!!, 0.05)
        val trend = h.trend.getValue(Kpi.FORCE)
        assertEquals(2, trend.size)
        assertEquals(a.forceKg!!, trend[0], 1e-6)
        assertEquals(SessionAnalysis.kpis(now).forceKg!!, trend[1], 1e-6)
    }
}

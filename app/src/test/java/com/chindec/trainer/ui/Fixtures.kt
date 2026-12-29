package com.chindec.trainer.ui

import android.content.Context
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.ble.LivePacket
import com.chindec.trainer.ble.MfgEntry
import com.chindec.trainer.ble.RawPacket
import com.chindec.trainer.ble.SeenDevice
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.ProfileEntity
import com.chindec.trainer.data.PullEntity
import com.chindec.trainer.data.RoutineEntity
import com.chindec.trainer.data.RoutineStepEntity
import com.chindec.trainer.data.SeedData
import com.chindec.trainer.data.SessionEntity
import com.chindec.trainer.data.StrengthRow
import com.chindec.trainer.data.StrengthSummary
import com.chindec.trainer.data.TrainingRepository
import com.chindec.trainer.data.pastSessionsOf
import com.chindec.trainer.data.toSpec
import com.chindec.trainer.domain.Achievements
import com.chindec.trainer.domain.AnalysisParams
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Baselines
import com.chindec.trainer.domain.DecodeResult
import com.chindec.trainer.domain.ForceAnalysis
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.domain.Freshness
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.MaxTestProtocol
import com.chindec.trainer.domain.PainStatus
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.PlannedRep
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SessionRewards
import com.chindec.trainer.domain.SessionType
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.TestPull
import com.chindec.trainer.domain.WarmupProtocol
import com.chindec.trainer.ui.components.gripNameOf
import com.chindec.trainer.ui.components.presetDescRes
import com.chindec.trainer.ui.components.routineTitleOf
import com.chindec.trainer.ui.live.LivePull
import com.chindec.trainer.ui.live.LiveState
import com.chindec.trainer.ui.live.SavedPull
import com.chindec.trainer.ui.train.GripMissing
import com.chindec.trainer.ui.train.RepResult
import com.chindec.trainer.ui.train.RoutineSummary
import com.chindec.trainer.ui.train.RunPhase
import com.chindec.trainer.ui.train.RunnerState
import com.chindec.trainer.ui.train.summarize
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Deterministic sample data for screenshot tests. */
object Fixtures {
    val NOW: Long = Instant.parse("2026-12-20T18:00:00Z").toEpochMilli()
    private const val DAY = 86_400_000L
    const val BW = 72.0
    private const val COUNTDOWN = 5

    val alex = ProfileEntity(id = 1, name = "Alex", bodyWeightKg = BW, createdAt = NOW - 120 * DAY)
    val sam = ProfileEntity(id = 2, name = "Sam", bodyWeightKg = 58.5, createdAt = NOW - 40 * DAY)

    val grips: List<GripEntity> = SeedData.grips.mapIndexed { i, g -> g.copy(id = i + 1L) }
    private val gripIds: Map<String, Long> = grips.associate { it.presetKey!! to it.id }
    private val hc = gripIds.getValue(SeedData.HALF_CRIMP)
    private val fc = gripIds.getValue(SeedData.FULL_CRIMP)

    val link = LinkState(
        LinkStatus.RECEIVING, deviceName = "IF_B7", address = "D4:3F:8A:21:7C:05", rssi = -61,
        sampleRateHz = 10.0, target = "IF_B7",
    )
    val searching = LinkState(LinkStatus.SCANNING, target = "IF_B7")
    val chrome = Chrome(link, listOf(alex, sam), alex)

    // ---------------------------------------------------------------- routines

    fun routineId(key: String): Long = SeedData.presetOrder.indexOf(key) + 1L

    private const val CUSTOM_ID = 50L

    val routines: List<RoutineEntity> = SeedData.presets.map { p ->
        RoutineEntity(id = routineId(p.key), name = p.name, isPreset = true, presetKey = p.key, createdAt = NOW - 120 * DAY)
    } + RoutineEntity(id = CUSTOM_ID, name = "Board day (short)", description = "Half crimp 4 × 7 s, full crimp 2 × 7 s", createdAt = NOW - 10 * DAY)

    val steps: List<RoutineStepEntity> = SeedData.presets.flatMap { p ->
        SeedData.presetSteps(p, gripIds)!!.map { it.copy(routineId = routineId(p.key)) }
    } + listOf(
        RoutineStepEntity(routineId = CUSTOM_ID, orderIndex = 0, gripId = hc, setType = SetType.WORK.name, sets = 4, targetPctLow = 80.0, targetPctHigh = 85.0),
        RoutineStepEntity(routineId = CUSTOM_ID, orderIndex = 1, gripId = fc, setType = SetType.WORK.name, sets = 2, targetPctLow = 75.0, targetPctHigh = 80.0),
    )

    fun routine(key: String): RoutineEntity = routines.first { it.presetKey == key }

    // ---------------------------------------------------------------- history

    /** Max tests: days ago → grip key → (left, right) best kg. */
    private val tests: List<Pair<Int, Map<String, Pair<Double, Double>>>> = listOf(
        63 to mapOf(SeedData.HALF_CRIMP to (41.0 to 44.5), SeedData.FULL_CRIMP to (42.6 to 46.0), SeedData.THREE_FINGER to (30.5 to 34.0)),
        42 to mapOf(SeedData.HALF_CRIMP to (42.5 to 46.0), SeedData.FULL_CRIMP to (43.9 to 47.3), SeedData.THREE_FINGER to (31.8 to 35.5)),
        21 to mapOf(SeedData.HALF_CRIMP to (44.0 to 47.4), SeedData.FULL_CRIMP to (45.1 to 48.8), SeedData.THREE_FINGER to (32.6 to 36.8)),
        2 to mapOf(SeedData.HALF_CRIMP to (45.2 to 48.6), SeedData.FULL_CRIMP to (46.4 to 49.7), SeedData.THREE_FINGER to (33.5 to 37.9)),
    )

    class History(val sessions: List<SessionEntity>, val pulls: List<PullEntity>)

    /**
     * Max holds sessions, days ago: a 70-day streak that ended two months ago (every 2–3 days), and
     * the current one with the max tests 42, 21 and 2 days ago (43 days today).
     */
    private val pastRun: List<Int> = List(27) { i -> 130 - i / 2 * 5 - i % 2 * 2 }
    private val currentRun: List<Int> = listOf(40, 38, 35, 33, 30, 28, 26, 23, 19, 16, 14, 12, 9, 7)
    private const val EARLY_DAYS_AGO = 9

    /** [today]: plus a max test this afternoon (records on half crimp). */
    private fun buildHistory(today: Boolean = false): History {
        val sessions = ArrayList<SessionEntity>()
        val pulls = ArrayList<PullEntity>()
        var pullId = 1L
        fun gripName(id: Long) = grips.first { it.id == id }.name
        // Max holds as planned (12 pulls, both hands back to back), each with its force trace; a
        // warm-up every fourth session. Over the weeks the holds get a little stronger and steadier.
        val plan = reps(null, SeedData.MAX_HOLDS)
        fun routineSession(sid: Long, start: Long, warm: Boolean, progress: Double, wobble: Double) {
            sessions += SessionEntity(
                id = sid, profileId = alex.id, profileName = alex.name, type = SessionType.ROUTINE.name,
                routineId = routineId(SeedData.MAX_HOLDS), routineName = "Max holds", startedAt = start,
                endedAt = start + 30 * 60_000L, bodyWeightKg = BW, freshness = Freshness.FRESH.name,
                painStatus = PainStatus.GREEN.name,
            )
            var t = start
            if (warm) {
                for (pct in listOf(40.0, 60.0, 80.0)) {
                    val kg = 45.0 * pct / 100.0
                    pulls += PullEntity(
                        id = pullId++, sessionId = sid, gripId = hc, gripName = gripName(hc), hand = Hand.LEFT.code,
                        setType = SetType.WARMUP.name, setIndex = 1, timestamp = t, peakKg = kg, avgKg = kg - 0.4,
                        durationSec = 5.0, rampSec = 1.5, holdSec = 5.0, sampleCount = 50, sampleRateHz = 10.0,
                    )
                    t += 30_000L
                }
            }
            plan.forEachIndexed { k, r ->
                val target = (r.targetMidKg ?: 30.0) * (0.95 + 0.05 * progress)
                // Each set a little below the one before.
                val avg = target - 0.1 - 0.35 * (r.setNumber - 1) + 0.3 * wobble
                val trace = holdTrace(avg, r.rampSec, r.holdSec, seed = k + wobble)
                pulls += PullEntity(
                    id = pullId++, sessionId = sid, gripId = r.gripId, gripName = gripName(r.gripId), hand = r.hand.code,
                    setType = r.setType.name, setIndex = r.setNumber, timestamp = t, peakKg = trace.max(), avgKg = avg,
                    durationSec = (trace.size - 1) / 10.0, rampSec = r.rampSec, holdSec = r.holdSec, targetKg = target,
                    targetPctLow = r.pctLow, targetPctHigh = r.pctHigh, timeInZonePct = 72.0 + 10.0 * progress + 3.0 * wobble + k % 5 * 2.0,
                    sampleCount = trace.size, sampleRateHz = 10.0, traceSummary = traceText(trace),
                )
                t += 65_000L
            }
        }
        val runs = pastRun + currentRun
        runs.forEachIndexed { i, daysAgo ->
            // One early morning (06:30 UTC).
            val start = NOW - daysAgo * DAY - (if (daysAgo == EARLY_DAYS_AGO) 690 * 60_000L else 0L)
            routineSession(300L + i, start, warm = i % 4 == 0, progress = i / (runs.size - 1.0), wobble = sin(i * 1.7))
        }
        tests.forEachIndexed { i, (daysAgo, values) ->
            val sid = 100L + i
            val start = NOW - daysAgo * DAY
            sessions += SessionEntity(
                id = sid, profileId = alex.id, profileName = alex.name, type = SessionType.TEST.name,
                routineId = routineId(SeedData.MAX_TEST), routineName = "Max test · main grips", startedAt = start,
                endedAt = start + 15 * 60_000L, bodyWeightKg = BW, freshness = Freshness.FRESH.name,
                painStatus = PainStatus.GREEN.name,
            )
            var t = start
            for ((key, lr) in values) {
                val gid = gripIds.getValue(key)
                for (attempt in 1..2) for (hand in Hand.entries) {
                    val best = if (hand == Hand.LEFT) lr.first else lr.second
                    val peak = if (attempt == 1) best - 0.7 else best
                    pulls += PullEntity(
                        id = pullId++, sessionId = sid, gripId = gid, gripName = gripName(gid), hand = hand.code,
                        setType = SetType.TEST.name, setIndex = attempt, timestamp = t, peakKg = peak, avgKg = peak * 0.94,
                        durationSec = 6.8, rampSec = 1.2, holdSec = 5.0, sampleCount = 69, sampleRateHz = 10.0,
                        traceSummary = traceText(effortTrace(peak, seed = attempt + i * 0.6)),
                    )
                    t += 70_000L
                }
            }
        }
        // One strength session, a little tired.
        val sid = 200L
        val start = NOW - 5 * DAY
        sessions += SessionEntity(
            id = sid, profileId = alex.id, profileName = alex.name, type = SessionType.ROUTINE.name,
            routineId = routineId(SeedData.STRENGTH), routineName = "Strength · 3 grips", startedAt = start,
            endedAt = start + 24 * 60_000L, bodyWeightKg = BW, freshness = Freshness.FATIGUED.name,
            painStatus = PainStatus.AMBER.name, notes = "Left ring finger a bit sore",
        )
        var t = start
        for (rep in reps(null, SeedData.STRENGTH)) {
            val target = rep.targetMidKg ?: continue
            pulls += PullEntity(
                id = pullId++, sessionId = sid, gripId = rep.gripId, gripName = gripName(rep.gripId), hand = rep.hand.code,
                setType = rep.setType.name, setIndex = rep.setNumber, timestamp = t, peakKg = target + 1.1, avgKg = target - 0.3,
                durationSec = 9.0, rampSec = 1.3, holdSec = 7.0, targetKg = target, targetPctLow = rep.pctLow,
                targetPctHigh = rep.pctHigh, timeInZonePct = 82.0, sampleCount = 90, sampleRateHz = 10.0,
            )
            t += 70_000L
        }
        if (today) {
            val sid = 400L
            val start = NOW - 40 * 60_000L
            sessions += SessionEntity(
                id = sid, profileId = alex.id, profileName = alex.name, type = SessionType.TEST.name,
                routineId = null, routineName = null, startedAt = start, endedAt = start + 6 * 60_000L,
                bodyWeightKg = BW, freshness = Freshness.FRESH.name, painStatus = PainStatus.GREEN.name,
            )
            MAX_TEST_PEAKS.forEachIndexed { k, peak ->
                pulls += PullEntity(
                    id = pullId++, sessionId = sid, gripId = hc, gripName = gripName(hc), hand = (if (k % 2 == 0) Hand.LEFT else Hand.RIGHT).code,
                    setType = SetType.TEST.name, setIndex = k / 2 + 1, timestamp = start + k * 70_000L, peakKg = peak, avgKg = peak * 0.94,
                    durationSec = 6.8, rampSec = 1.2, holdSec = 5.0, sampleCount = 69, sampleRateHz = 10.0,
                    traceSummary = traceText(effortTrace(peak, seed = k.toDouble())),
                )
            }
        }
        return History(sessions.sortedByDescending { it.startedAt }, pulls)
    }

    private val testPulls: List<TestPull> = tests.flatMapIndexed { i, (daysAgo, values) ->
        values.flatMap { (key, lr) ->
            listOf(
                TestPull(100L + i, gripIds.getValue(key), Hand.LEFT, lr.first, NOW - daysAgo * DAY),
                TestPull(100L + i, gripIds.getValue(key), Hand.RIGHT, lr.second, NOW - daysAgo * DAY),
            )
        }
    }

    /** Baselines from the max tests only (needed before [reps] can scale the training session). */
    val baselines: BaselineSet = Baselines.compute(testPulls)

    /** The same climber after also testing two of the two-finger grips (middle–ring left 13 % weaker). */
    val baselinesWithTwoFingers: BaselineSet = Baselines.compute(
        testPulls + listOf(
            TestPull(104L, gripIds.getValue(SeedData.TWO_IM_OPEN), Hand.LEFT, 24.5, NOW - DAY),
            TestPull(104L, gripIds.getValue(SeedData.TWO_IM_OPEN), Hand.RIGHT, 26.0, NOW - DAY),
            TestPull(104L, gripIds.getValue(SeedData.TWO_MR_OPEN), Hand.LEFT, 21.0, NOW - DAY),
            TestPull(104L, gripIds.getValue(SeedData.TWO_MR_OPEN), Hand.RIGHT, 24.2, NOW - DAY),
        ),
    )

    val history: History = buildHistory()

    /** The saved sessions as the report and the routine history read them. */
    val past: List<PastSession> by lazy { pastSessionsOf(history.sessions, history.pulls) }

    /** The latest saved Max holds session, and the latest max test. */
    val lastMaxHolds: SessionEntity get() = history.sessions.first { it.routineId == routineId(SeedData.MAX_HOLDS) }
    val lastTest: SessionEntity get() = history.sessions.first { it.type == SessionType.TEST.name }

    fun pullsOf(s: SessionEntity): List<PullEntity> = history.pulls.filter { it.sessionId == s.id }

    // ---------------------------------------------------------------- rewards

    val ZONE: ZoneId = ZoneOffset.UTC
    val today: LocalDate = Instant.ofEpochMilli(NOW).atZone(ZONE).toLocalDate()

    private fun gamificationOf(h: History): Gamification =
        Achievements.compute(TrainingRepository.logOf(h.sessions, h.pulls), today, ZONE, TrainingRepository.gripSets(grips))

    /** Streak, stats and badges of [history]: 43 days, best 70, 46 sessions. */
    val gamification: Gamification by lazy { gamificationOf(history) }

    /** What today's max test ([maxTestDone]) earned on top of [history]. */
    val celebration: SessionRewards by lazy {
        Achievements.rewards(gamification, gamificationOf(buildHistory(today = true)), emptySet(), ZONE).copy(askReminders = true)
    }

    fun rows(b: BaselineSet = baselines): List<StrengthRow> = StrengthSummary.rows(grips, b, BW)

    fun summaries(b: BaselineSet = baselines): List<RoutineSummary> = summarize(routines, steps, b, COUNTDOWN, grips)

    // ---------------------------------------------------------------- force traces

    /** A saved hold (10 points a second): the ramp, then about [avg] with a little wobble, fading at the end. */
    private fun holdTrace(avg: Double, rampSec: Double, holdSec: Double, seed: Double): List<Double> {
        val n = ((rampSec + holdSec) * 10).roundToInt() + 1
        return List(n) { i ->
            val t = i / 10.0
            if (t < rampSec) {
                0.5 + (avg * 1.02 - 0.5) * (t / rampSec)
            } else {
                val h = (t - rampSec) / holdSec
                avg * (1.02 - 0.05 * h + 0.012 * sin(t * 2.3 + seed) + 0.006 * sin(t * 7.1 + seed))
            }
        }
    }

    /** A saved all-out pull over 6.8 s: up to [peak] about two seconds in, then a slow fade. */
    private fun effortTrace(peak: Double, seed: Double): List<Double> {
        val raw = List(69) { i ->
            val t = i / 10.0
            if (t < 1.2) {
                0.5 + (0.97 - 0.5 / peak) * peak * (t / 1.2)
            } else {
                peak * (0.97 + 0.03 * exp(-((t - 2.0) / 0.5).pow(2)) - 0.05 * (t - 1.2) / 5.6 + 0.006 * sin(t * 5.3 + seed))
            }
        }
        val top = raw.max()
        return raw.map { it * peak / top }
    }

    private fun traceText(trace: List<Double>): String = trace.joinToString(";") { String.format(Locale.US, "%.2f", it) }

    /** A one-hand pull: rest, ramp, hold around [peak] with a little wobble, release. */
    fun pullCurve(peak: Double, holdSec: Double = 7.0, t0: Long = 0L, rampSec: Double = 1.2): List<ForceSample> {
        val hz = 10
        val total = 0.5 + rampSec + holdSec + 0.6 + 0.5
        return List((total * hz).toInt()) { i ->
            val t = i.toDouble() / hz
            val holdEnd = 0.5 + rampSec + holdSec
            val kg = when {
                t < 0.5 -> 0.3
                t < 0.5 + rampSec -> 0.3 + (peak * 0.96 - 0.3) * ((t - 0.5) / rampSec)
                t < holdEnd -> peak * (0.965 + 0.025 * sin(t * 2.1) + 0.01 * sin(t * 7.3))
                t < holdEnd + 0.6 -> peak * 0.95 * (1 - (t - holdEnd) / 0.6)
                else -> 0.2
            }
            ForceSample(t0 + i * 100L, kg)
        }
    }

    /** A pull as the runner records it: from the start of the ramp to the end of the hold. */
    fun result(rep: PlannedRep, peak: Double, t0: Long = 0L): RepResult {
        val holdStart = t0 + ((0.5 + rep.rampSec) * 1000).toLong()
        val holdEnd = holdStart + (rep.holdSec * 1000).toLong()
        val samples = pullCurve(peak, rep.holdSec, t0, rep.rampSec).filter { it.tMs in t0 + 500..holdEnd }
        val window = samples.filter { it.tMs in holdStart..holdEnd }
        val low = rep.targetLowKg
        val high = rep.targetHighKg
        val inZone = if (low != null && high != null && window.isNotEmpty()) window.count { it.kg in low..high } * 100.0 / window.size else null
        return RepResult(
            rep = rep, peakKg = samples.maxOf { it.kg }, avgKg = window.map { it.kg }.average(), timeInZonePct = inZone,
            samples = samples, holdStartMs = holdStart, holdEndMs = holdEnd, skipped = false,
        )
    }

    // ---------------------------------------------------------------- runner

    private fun specs(ctx: Context?, key: String) = steps.filter { it.routineId == routineId(key) }.sortedBy { it.orderIndex }.map { s ->
        val g = grips.first { it.id == s.gripId }
        s.toSpec(ctx?.gripNameOf(g) ?: g.name)
    }

    private fun warmupSpecs(ctx: Context?, key: String) = WarmupProtocol.steps(specs(ctx, key)) { id -> grips.firstOrNull { it.id == id }?.fingers }

    /** Planned reps of a preset (with the built-in warm-up if asked); grip names are localized when a [ctx] is given. */
    fun reps(ctx: Context?, key: String, warmup: Boolean = false, b: BaselineSet = baselines): List<PlannedRep> {
        val all = (if (warmup) warmupSpecs(ctx, key) else emptyList()) + specs(ctx, key)
        return WarmupProtocol.withTransition(RoutinePlanner.build(all, b.maxes, extraWeakSet = true))
    }

    /** The plan screen like the runner builds it; [warmGrips] were pulled hard on in the last 30 min. */
    fun runnerSetup(ctx: Context, key: String = SeedData.STRENGTH, b: BaselineSet = baselines, warmGrips: Set<Long> = emptySet()): RunnerState {
        val base = specs(ctx, key)
        val available = base.none { it.setType == SetType.WARMUP }
        val full = if (available) warmupSpecs(ctx, key) else emptyList()
        val cold = full.filter { it.gripId !in warmGrips }
        val switchAdds = cold.ifEmpty { full }
        val warmup = cold.isNotEmpty() && WarmupProtocol.recommended(base)
        val r = WarmupProtocol.withTransition(
            RoutinePlanner.build((if (warmup) switchAdds else emptyList()) + base, b.maxes, extraWeakSet = true),
        )
        val warmReps = RoutinePlanner.build(switchAdds, emptyMap())
        val missing = r.filter { !it.isMaxEffort && it.setType != SetType.WARMUP && it.maxKg == null }.groupBy { it.gripId }
            .map { (gid, list) -> GripMissing(gid, list.first().gripName, list.map { it.hand }.distinct()) }
        return RunnerState(
            loading = false, title = ctx.routineTitleOf(routine(key)),
            description = presetDescRes(key)?.let { ctx.getString(it) }.orEmpty(), reps = r, missingMax = missing,
            estimatedSec = RoutinePlanner.estimateDurationSec(r, COUNTDOWN), bodyWeightKg = BW, profileName = alex.name,
            warmupAvailable = available, includeWarmup = warmup, warmupPulls = warmReps.size,
            warmupSec = RoutinePlanner.estimateDurationSec(warmReps, COUNTDOWN) + WarmupProtocol.TRANSITION_SEC,
            warmGrips = full.size - cold.size, allWarm = full.isNotEmpty() && cold.isEmpty(),
        )
    }

    fun runnerHold(ctx: Context): Pair<RunnerState, Double> {
        val base = runnerSetup(ctx)
        val i = base.reps.indexOfFirst { it.setType == SetType.WORK } + 2
        val rep = base.reps[i]
        val mid = rep.targetMidKg!!
        val state = base.copy(
            index = i, phase = RunPhase.HOLD, phaseTotalMs = (rep.holdSec * 1000).toLong(), phaseRemainingMs = 3_400L,
            results = base.reps.take(i).mapIndexed { k, r -> result(r, r.targetMidKg!! + 0.6, k * 60_000L) },
            repPeakKg = mid + 0.5, elapsedSec = 205,
        )
        return state to mid + 0.2
    }

    /** A routine pull for a user without a max for that grip: % effort, no target zone. */
    fun runnerHoldNoMax(ctx: Context): Pair<RunnerState, Double> {
        val base = runnerSetup(ctx, SeedData.STRENGTH_TWO)
        val i = base.reps.indexOfFirst { it.setType == SetType.WORK }
        val rep = base.reps[i]
        val state = base.copy(
            index = i, phase = RunPhase.HOLD, phaseTotalMs = (rep.holdSec * 1000).toLong(), phaseRemainingMs = 4_100L,
            results = base.reps.take(i).mapIndexed { k, r -> result(r, 14.0 + k, k * 30_000L) },
            repPeakKg = 21.5, elapsedSec = 412,
        )
        return state to 20.8
    }

    fun runnerRest(ctx: Context): RunnerState {
        val base = runnerSetup(ctx)
        val i = base.reps.indexOfFirst { it.setType == SetType.WORK } + 1
        val rep = base.reps[i]
        return base.copy(
            index = i, phase = RunPhase.REST, phaseTotalMs = rep.restAfterSec * 1000L, phaseRemainingMs = 48_000L,
            // Left right on target, right a little under (a hold settles at about 96.5 % of the curve's peak).
            results = base.reps.take(i + 1).mapIndexed { k, r ->
                result(r, r.targetMidKg!! / 0.965 + if (r.hand == Hand.LEFT) 0.2 else -1.7, k * 60_000L)
            },
            elapsedSec = 120,
        )
    }

    private fun maxTest(ctx: Context): RunnerState {
        val g = grips.first()
        val name = ctx.gripNameOf(g)
        val r = RoutinePlanner.build(listOf(MaxTestProtocol.step(g.id, name)), baselines.maxes)
        return RunnerState(
            loading = false, title = ctx.getString(R.string.max_test_title, name), description = ctx.getString(R.string.max_test_desc),
            reps = r, estimatedSec = RoutinePlanner.estimateDurationSec(r, COUNTDOWN), bodyWeightKg = BW, profileName = alex.name,
        )
    }

    /** Right hand, first attempt, currently above the previous max (48.6 kg). */
    fun maxTestHold(ctx: Context): Pair<RunnerState, Double> {
        val s = maxTest(ctx)
        return s.copy(
            index = 1, phase = RunPhase.HOLD, phaseTotalMs = 5_000L, phaseRemainingMs = 2_100L,
            results = listOf(result(s.reps[0], 45.0)), repPeakKg = 49.3, elapsedSec = 75,
        ) to 48.9
    }

    /** Today's half crimp test: left, right, left, right. */
    private val MAX_TEST_PEAKS = listOf(45.0, 49.3, 45.9, 48.1)

    fun maxTestDone(ctx: Context): RunnerState {
        val s = maxTest(ctx)
        return s.copy(
            index = s.reps.lastIndex, phase = RunPhase.DONE,
            results = s.reps.mapIndexed { i, r -> result(r, MAX_TEST_PEAKS[i], i * 70_000L) }, elapsedSec = 4 * 60 + 40,
            past = past,
        )
    }

    /**
     * Max holds just finished, before saving: each set a little weaker, against the sessions before.
     * [offKg] off every target: a heavy day.
     */
    fun maxHoldsDone(ctx: Context, offKg: Double = 0.0): RunnerState {
        val base = runnerSetup(ctx, SeedData.MAX_HOLDS)
        val results = base.reps.mapIndexed { k, r ->
            result(r, (r.targetMidKg ?: 20.0) / 0.965 + offKg + 0.3 - 0.25 * (r.setNumber - 1), k * 60_000L)
        }
        return base.copy(
            index = base.reps.lastIndex, phase = RunPhase.DONE, results = results, elapsedSec = 24 * 60 + 10,
            routineId = routineId(SeedData.MAX_HOLDS), past = past,
        )
    }

    /** Saved: what it earned, before Done. */
    fun maxTestRewards(ctx: Context): RunnerState = maxTestDone(ctx).copy(rewards = celebration)

    // ---------------------------------------------------------------- live

    fun live(): Pair<LiveState, List<ForceSample>> {
        val trace = pullCurve(46.4, holdSec = 6.0, t0 = 50_000L)
        val m = ForceAnalysis.analyze(trace, AnalysisParams())!!
        val pending = LivePull(trace, m.peakKg, m.avgKg, m.durationSec, m.windowStartMs, m.windowEndMs, hc)
        val saved = listOf(
            SavedPull(901, hc, "Half Crimp", Hand.LEFT, 45.6, 42.8, NOW - 95_000L),
            SavedPull(902, hc, "Half Crimp", Hand.RIGHT, 48.1, 45.0, NOW - 40_000L),
        )
        return LiveState(gripId = hc, pulling = false, peakKg = m.peakKg, pending = pending, sessionId = 900, saved = saved) to trace
    }

    // ---------------------------------------------------------------- inspector

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    private val payload = bytes(0x0B, 0x16, 0x52, 0x0A, 0x01, 0x00, 0x2F, 0x00, 0x00, 0x01, 0x10, 0x22, 0x00, 0x00)

    val packet = LivePacket(
        packet = RawPacket(
            address = "D4:3F:8A:21:7C:05", name = "IF_B7", rssi = -61, timestampMs = 0L,
            manufacturer = listOf(MfgEntry(0x0100, payload)),
            rawRecord = bytes(0x02, 0x01, 0x06, 0x06, 0x09, 0x49, 0x46, 0x5F, 0x42, 0x37, 0x11, 0xFF, 0x00, 0x01) + payload,
        ),
        entry = MfgEntry(0x0100, payload),
        decode = DecodeResult.Ok(raw = 4130, grossKg = 41.30, netKg = 41.30),
    )

    val devices = listOf(
        SeenDevice("D4:3F:8A:21:7C:05", "IF_B7", -61, 0L, 1532, listOf(0x0100)),
        SeenDevice("6C:1D:EB:90:44:A2", null, -84, 0L, 37, listOf(0x004C)),
    )
}

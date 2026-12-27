package com.chindec.trainer.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** A saved session, reduced to what streaks, stats and badges need. */
data class SessionLog(val id: Long, val startedAt: Long, val bodyWeightKg: Double)

/** A saved pull, reduced likewise (no force trace). */
data class PullLog(
    val sessionId: Long,
    val gripId: Long,
    val hand: Hand,
    val setType: SetType?,
    val timestamp: Long,
    val peakKg: Double,
    val durationSec: Double,
    val timeInZonePct: Double?,
)

/** One user's history. */
data class TrainingLog(val sessions: List<SessionLog> = emptyList(), val pulls: List<PullLog> = emptyList())

/** The built-in grips some badges look at. */
data class GripSets(val main: Set<Long> = emptySet(), val twoFinger: Set<Long> = emptySet())

enum class BadgeGroup { STREAK, SESSIONS, VOLUME, STRENGTH, HABITS }

/** Drawn on badges that have no number. */
enum class Glyph { BALANCE, TARGET, RAMP, SUNRISE }

/**
 * Everything is earned from the saved history alone, so badges follow a restored backup and a
 * deleted session. [target] is what [BadgeState.progress] counts towards.
 */
enum class Badge(val key: String, val group: BadgeGroup, val target: Double, val mark: String = "", val glyph: Glyph? = null) {
    STREAK_7("streak_7", BadgeGroup.STREAK, 7.0, "7"),
    STREAK_30("streak_30", BadgeGroup.STREAK, 30.0, "30"),
    STREAK_100("streak_100", BadgeGroup.STREAK, 100.0, "100"),
    STREAK_365("streak_365", BadgeGroup.STREAK, 365.0, "365"),
    FIRST_SESSION("first_session", BadgeGroup.SESSIONS, 1.0, "1"),
    SESSIONS_10("sessions_10", BadgeGroup.SESSIONS, 10.0, "10"),
    SESSIONS_50("sessions_50", BadgeGroup.SESSIONS, 50.0, "50"),
    SESSIONS_100("sessions_100", BadgeGroup.SESSIONS, 100.0, "100"),
    /** Time under tension, seconds. */
    TUT_10M("tut_10m", BadgeGroup.VOLUME, 600.0, "10m"),
    TUT_1H("tut_1h", BadgeGroup.VOLUME, 3_600.0, "1h"),
    TUT_5H("tut_5h", BadgeGroup.VOLUME, 18_000.0, "5h"),
    PULLS_1000("pulls_1000", BadgeGroup.VOLUME, 1_000.0, "1k"),
    FIRST_TEST("first_test", BadgeGroup.STRENGTH, 1.0, "1"),
    MAIN_GRIPS("main_grips", BadgeGroup.STRENGTH, 3.0, "3"),
    TWO_FINGERS("two_fingers", BadgeGroup.STRENGTH, 1.0, "2"),
    /** Best max test of a grip and hand over its first one, %. */
    GAIN_5("gain_5", BadgeGroup.STRENGTH, 5.0, "+5"),
    GAIN_10("gain_10", BadgeGroup.STRENGTH, 10.0, "+10"),
    GAIN_20("gain_20", BadgeGroup.STRENGTH, 20.0, "+20"),
    /** One hand's max test, % of body weight. */
    BW_50("bw_50", BadgeGroup.STRENGTH, 50.0, "50"),
    BW_75("bw_75", BadgeGroup.STRENGTH, 75.0, "75"),
    BW_100("bw_100", BadgeGroup.STRENGTH, 100.0, "100"),
    BALANCED("balanced", BadgeGroup.HABITS, 1.0, glyph = Glyph.BALANCE),
    /** Average time in the target zone over a session, %. */
    ON_TARGET("on_target", BadgeGroup.HABITS, 90.0, glyph = Glyph.TARGET),
    WARMUPS_10("warmups_10", BadgeGroup.HABITS, 10.0, glyph = Glyph.RAMP),
    EARLY_BIRD("early_bird", BadgeGroup.HABITS, 1.0, glyph = Glyph.SUNRISE),
    ;

    /** Done or not: nothing to count towards. */
    val binary: Boolean get() = target == 1.0

    companion object {
        fun byKey(key: String?): Badge? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Looks for the app, named after climbing rock. Slate is there from the start; each other one
 * comes with a badge.
 */
enum class Look(val key: String, val unlockedBy: Badge?) {
    SLATE("slate", null),
    GRANITE("granite", Badge.STREAK_7),
    SANDSTONE("sandstone", Badge.SESSIONS_10),
    LIMESTONE("limestone", Badge.TUT_1H),
    CONGLOMERATE("conglomerate", Badge.STREAK_30),
    BASALT("basalt", Badge.SESSIONS_50),
    QUARTZITE("quartzite", Badge.GAIN_10),
    ;

    companion object {
        fun byKey(key: String?): Look? = entries.firstOrNull { it.key == key }

        /** The looks [badges] unlock. */
        fun unlockedBy(badges: Collection<Badge>): List<Look> = entries.filter { l -> badges.any { it == l.unlockedBy } }
    }
}

data class BadgeState(val badge: Badge, val unlockedAt: Long?, val progress: Double) {
    val unlocked: Boolean get() = unlockedAt != null

    /** 0..1 towards [Badge.target]. */
    val fraction: Float get() = if (unlocked) 1f else (progress / badge.target).coerceIn(0.0, 1.0).toFloat()
}

/** Best max test of one grip and hand, and its first one. */
data class GripRecord(
    val gripId: Long,
    val hand: Hand,
    val bestKg: Double,
    val bestAt: Long,
    val bestPctBw: Double?,
    val firstKg: Double,
    val firstAt: Long,
) {
    /** Best over first, %. 0 until a later test beats the first one. */
    val gainPct: Double get() = if (firstKg > 0.0) (bestKg - firstKg) / firstKg * 100.0 else 0.0
    val testedOnce: Boolean get() = bestAt == firstAt
}

data class TrainingStats(
    val sessions: Int = 0,
    val activeDays: Int = 0,
    val pulls: Int = 0,
    /** Time under tension, seconds. */
    val tutSec: Double = 0.0,
    /** Average time in the target zone over every pull that had one, %. */
    val inZonePct: Double? = null,
    /** Pulls per day trained (local calendar; a session counts on the day it started). */
    val days: Map<LocalDate, Int> = emptyMap(),
    /** This week, from Monday. */
    val weekSessions: Int = 0,
    val weekPulls: Int = 0,
    val weekTutSec: Double = 0.0,
)

/** Streak, stats, records and badges of one user on [today]. */
data class Gamification(
    val today: LocalDate,
    val streak: Streak = Streak(),
    val stats: TrainingStats = TrainingStats(),
    val records: List<GripRecord> = emptyList(),
    val badges: List<BadgeState> = Badge.entries.map { BadgeState(it, null, 0.0) },
) {
    val unlocked: Set<Badge> get() = badges.filter { it.unlocked }.mapTo(LinkedHashSet()) { it.badge }

    fun state(b: Badge): BadgeState = badges.firstOrNull { it.badge == b } ?: BadgeState(b, null, 0.0)

    fun isUnlocked(look: Look): Boolean {
        val by = look.unlockedBy ?: return true
        return state(by).unlocked
    }

    fun record(gripId: Long, hand: Hand): GripRecord? = records.firstOrNull { it.gripId == gripId && it.hand == hand }
}

/** A max test that beat the best one of its grip and hand ([previousKg] null: the first test). */
data class NewRecord(val gripId: Long, val hand: Hand, val kg: Double, val previousKg: Double?)

/** What saving a session earned. */
data class SessionRewards(
    val after: Gamification,
    /** The first session of the day: the streak went on. */
    val streakKept: Boolean,
    /** It started a new streak. */
    val streakStarted: Boolean,
    val newBadges: List<Badge>,
    val newRecords: List<NewRecord>,
    val newLooks: List<Look>,
    /** Offer to turn notifications on. */
    val askReminders: Boolean = false,
) {
    val worthShowing: Boolean get() = streakKept || newBadges.isNotEmpty() || newRecords.isNotEmpty()
}

object Achievements {
    /** Both hands within this much in a max test. */
    const val BALANCED_PCT = 5.0
    /** Sessions started from [NIGHT_HOUR] until this hour are early. */
    const val EARLY_HOUR = 8
    /** Earlier than this is still the night before. */
    const val NIGHT_HOUR = 4
    /** Pulls with a target zone a session needs for [Badge.ON_TARGET]. */
    const val MIN_ZONE_PULLS = 6
    private val GAIN = listOf(Badge.GAIN_5, Badge.GAIN_10, Badge.GAIN_20)
    private val BW = listOf(Badge.BW_50, Badge.BW_75, Badge.BW_100)
    private val TUT = listOf(Badge.TUT_10M, Badge.TUT_1H, Badge.TUT_5H)
    private val SESSIONS = listOf(Badge.FIRST_SESSION, Badge.SESSIONS_10, Badge.SESSIONS_50, Badge.SESSIONS_100)
    private val STREAKS = listOf(Badge.STREAK_7, Badge.STREAK_30, Badge.STREAK_100, Badge.STREAK_365)

    fun compute(log: TrainingLog, today: LocalDate, zone: ZoneId, grips: GripSets = GripSets()): Gamification {
        val sessions = log.sessions.sortedBy { it.startedAt }
        val byId = sessions.associateBy { it.id }
        val pulls = log.pulls.filter { it.sessionId in byId }.sortedBy { it.timestamp }
        fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        fun startOf(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val sessionDay = sessions.associate { it.id to day(it.startedAt) }

        val streak = Streaks.compute(sessionDay.values, today)

        // ------------------------------------------------------------ stats
        val perDay = LinkedHashMap<LocalDate, Int>()
        for (s in sessions) perDay.getOrPut(sessionDay.getValue(s.id)) { 0 }
        for (p in pulls) {
            val d = sessionDay.getValue(p.sessionId)
            perDay[d] = (perDay[d] ?: 0) + 1
        }
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekIds = sessions.filter { s ->
            val d = sessionDay.getValue(s.id)
            !d.isBefore(weekStart) && !d.isAfter(today)
        }.mapTo(HashSet()) { it.id }
        val weekPulls = pulls.filter { it.sessionId in weekIds }
        val zones = pulls.mapNotNull { it.timeInZonePct }
        val stats = TrainingStats(
            sessions = sessions.size,
            activeDays = perDay.size,
            pulls = pulls.size,
            tutSec = pulls.sumOf { it.durationSec },
            inZonePct = if (zones.isEmpty()) null else zones.average(),
            days = perDay,
            weekSessions = weekIds.size,
            weekPulls = weekPulls.size,
            weekTutSec = weekPulls.sumOf { it.durationSec },
        )

        // ------------------------------------------------------------ records
        val tests = pulls.filter { it.setType == SetType.TEST && it.peakKg > 0.0 }
        fun pctBw(p: PullLog): Double? = StrengthMath.pctBodyWeight(p.peakKg, byId.getValue(p.sessionId).bodyWeightKg)
        val byGripHand = tests.groupBy { it.gripId to it.hand }
        val records = byGripHand.map { (key, list) ->
            val firstSession = list.first().sessionId
            val first = list.filter { it.sessionId == firstSession }.maxBy { it.peakKg }
            val best = list.maxBy { it.peakKg }
            GripRecord(key.first, key.second, best.peakKg, best.timestamp, pctBw(best), first.peakKg, first.timestamp)
        }.sortedWith(compareBy({ it.gripId }, { it.hand.ordinal }))

        // ------------------------------------------------------------ badges
        val unlocked = HashMap<Badge, Long>()
        val progress = HashMap<Badge, Double>()
        fun unlock(b: Badge, at: Long) {
            val cur = unlocked[b]
            if (cur == null || at < cur) unlocked[b] = at
        }

        for (b in SESSIONS) {
            progress[b] = sessions.size.toDouble()
            val n = b.target.toInt()
            if (sessions.size >= n) unlock(b, sessions[n - 1].startedAt)
        }

        val runs = Streaks.runs(sessionDay.values.filter { !it.isAfter(today) })
        for (b in STREAKS) {
            progress[b] = streak.days.toDouble()
            runs.mapNotNull { Streaks.reached(it, b.target.toInt(), today) }.minOrNull()?.let { unlock(b, startOf(it)) }
        }

        var tut = 0.0
        pulls.forEachIndexed { i, p ->
            tut += p.durationSec
            for (b in TUT) if (tut >= b.target) unlock(b, p.timestamp)
            if (i + 1 == Badge.PULLS_1000.target.toInt()) unlock(Badge.PULLS_1000, p.timestamp)
        }
        for (b in TUT) progress[b] = tut
        progress[Badge.PULLS_1000] = pulls.size.toDouble()

        tests.firstOrNull()?.let { unlock(Badge.FIRST_TEST, it.timestamp) }
        val firstTestOfGrip = HashMap<Long, Long>()
        for (p in tests) if (p.gripId !in firstTestOfGrip) firstTestOfGrip[p.gripId] = p.timestamp
        val mainTested = grips.main.filter { it in firstTestOfGrip }
        progress[Badge.MAIN_GRIPS] = mainTested.size.toDouble()
        if (grips.main.isNotEmpty() && mainTested.size == grips.main.size) {
            unlock(Badge.MAIN_GRIPS, mainTested.maxOf { firstTestOfGrip.getValue(it) })
        }
        tests.firstOrNull { it.gripId in grips.twoFinger }?.let { unlock(Badge.TWO_FINGERS, it.timestamp) }

        var bestGain = 0.0
        for ((_, list) in byGripHand) {
            val firstSession = list.first().sessionId
            val firstKg = list.filter { it.sessionId == firstSession }.maxOf { it.peakKg }
            for (p in list) {
                if (p.sessionId == firstSession) continue
                val gain = (p.peakKg - firstKg) / firstKg * 100.0
                if (gain > bestGain) bestGain = gain
                for (b in GAIN) if (gain >= b.target) unlock(b, p.timestamp)
            }
        }
        for (b in GAIN) progress[b] = bestGain

        var bestPct = 0.0
        for (p in tests) {
            val pct = pctBw(p) ?: continue
            if (pct > bestPct) bestPct = pct
            for (b in BW) if (pct >= b.target) unlock(b, p.timestamp)
        }
        for (b in BW) progress[b] = bestPct

        for ((_, list) in tests.groupBy { it.sessionId to it.gripId }) {
            val l = list.filter { it.hand == Hand.LEFT }.maxOfOrNull { it.peakKg } ?: continue
            val r = list.filter { it.hand == Hand.RIGHT }.maxOfOrNull { it.peakKg } ?: continue
            val a = StrengthMath.asymmetryPct(l, r) ?: continue
            if (a <= BALANCED_PCT) unlock(Badge.BALANCED, list.maxOf { it.timestamp })
        }

        var bestZone = 0.0
        for ((sid, list) in pulls.groupBy { it.sessionId }) {
            val z = list.mapNotNull { it.timeInZonePct }
            if (z.size < MIN_ZONE_PULLS) continue
            val avg = z.average()
            if (avg > bestZone) bestZone = avg
            if (avg >= Badge.ON_TARGET.target) unlock(Badge.ON_TARGET, byId.getValue(sid).startedAt)
        }
        progress[Badge.ON_TARGET] = bestZone

        val warmed = pulls.filter { it.setType == SetType.WARMUP }.mapTo(HashSet()) { it.sessionId }
        val warmSessions = sessions.filter { it.id in warmed }
        progress[Badge.WARMUPS_10] = warmSessions.size.toDouble()
        val n = Badge.WARMUPS_10.target.toInt()
        if (warmSessions.size >= n) unlock(Badge.WARMUPS_10, warmSessions[n - 1].startedAt)

        sessions.firstOrNull { Instant.ofEpochMilli(it.startedAt).atZone(zone).hour in NIGHT_HOUR until EARLY_HOUR }
            ?.let { unlock(Badge.EARLY_BIRD, it.startedAt) }

        for (b in Badge.entries) if (b.binary) progress[b] = if (b in unlocked) 1.0 else 0.0
        val badges = Badge.entries.map { BadgeState(it, unlocked[it], progress[it] ?: 0.0) }
        return Gamification(today, streak, stats, records, badges)
    }

    /**
     * What a session earned: [before] and [after] are the history without and with it, on the same
     * day. A badge is new until seen ([seen] keys) when it unlocked in the last few days, so one a
     * streak reached on a rest day shows with the next session, and older ones (history from before
     * badges existed) wait in the badges screen instead.
     */
    fun rewards(before: Gamification, after: Gamification, seen: Set<String>, zone: ZoneId): SessionRewards {
        val since = after.today.minusDays(Streaks.REST_DAYS + 1L).atStartOfDay(zone).toInstant().toEpochMilli()
        val newBadges = after.badges.filter { st ->
            val at = st.unlockedAt
            at != null && at >= since && st.badge.key !in seen
        }
            .sortedBy { it.unlockedAt ?: 0L }
            .map { it.badge }
        val newRecords = after.records.mapNotNull { r ->
            val prev = before.record(r.gripId, r.hand)
            if (prev == null || r.bestKg > prev.bestKg + 1e-9) NewRecord(r.gripId, r.hand, r.bestKg, prev?.bestKg) else null
        }
        return SessionRewards(
            after = after,
            streakKept = !before.streak.trainedToday && after.streak.trainedToday,
            streakStarted = !before.streak.alive && after.streak.alive,
            newBadges = newBadges,
            newRecords = newRecords,
            newLooks = Look.unlockedBy(newBadges),
        )
    }
}

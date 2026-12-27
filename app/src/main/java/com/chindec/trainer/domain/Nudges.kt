package com.chindec.trainer.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the daily check may tell a user. */
sealed interface Nudge {
    /** Today is the last day to keep the streak and they haven't trained yet. */
    data class KeepStreak(val days: Int) : Nudge

    /** Badges that unlocked today without a session (a streak reached on a rest day). */
    data class Unlocked(val badges: List<Badge>, val looks: List<Look>) : Nudge

    /** Sunday: how the week went. */
    data class WeekRecap(val sessions: Int, val pulls: Int, val tutSec: Double, val streakDays: Int) : Nudge
}

object Nudges {
    fun daily(
        g: Gamification,
        zone: ZoneId,
        streakReminders: Boolean,
        rewards: Boolean,
        seen: Set<String>,
    ): List<Nudge> {
        val out = ArrayList<Nudge>()
        val s = g.streak
        if (streakReminders && s.alive && !s.trainedToday && s.keepBy == g.today) out += Nudge.KeepStreak(s.days)
        if (rewards) {
            val fresh = g.badges.filter { st ->
                val at = st.unlockedAt
                at != null && st.badge.key !in seen && Instant.ofEpochMilli(at).atZone(zone).toLocalDate() == g.today
            }.sortedBy { it.unlockedAt ?: 0L }.map { it.badge }
            if (fresh.isNotEmpty()) out += Nudge.Unlocked(fresh, Look.unlockedBy(fresh))
            if (g.today.dayOfWeek == DayOfWeek.SUNDAY && g.stats.weekSessions > 0) {
                out += Nudge.WeekRecap(g.stats.weekSessions, g.stats.weekPulls, g.stats.weekTutSec, s.days)
            }
        }
        return out
    }

    /** Milliseconds from [now] to the next [hour]:00, tomorrow's once it has passed. */
    fun delayToNextMs(hour: Int, now: ZonedDateTime): Long {
        val day = now.toLocalDate()
        var next = day.atTime(hour, 0).atZone(now.zone)
        if (!next.isAfter(now)) next = day.plusDays(1).atTime(hour, 0).atZone(now.zone)
        return Duration.between(now, next).toMillis()
    }
}

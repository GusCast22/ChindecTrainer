package com.chindec.trainer.notify

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.data.TrainingRepository
import com.chindec.trainer.domain.Achievements
import com.chindec.trainer.domain.Nudge
import com.chindec.trainer.domain.Nudges
import com.chindec.trainer.ui.components.badgeDescRes
import com.chindec.trainer.ui.components.badgeNameRes
import com.chindec.trainer.ui.components.fmtTut
import com.chindec.trainer.ui.components.lookNameRes
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Once a day at the reminder hour: streak reminders, badges unlocked on rest days, Sunday recap. */
object DailyCheck {
    private const val WORK = "daily_check"
    private const val PREFS = "notifications"
    private const val KIND_STREAK = 1
    private const val KIND_UNLOCKED = 2
    private const val KIND_WEEK = 3

    /**
     * Schedules the check at [hour] (cancels it when [on] is false). [replace] moves an existing
     * schedule to the new hour; otherwise it is kept.
     */
    fun schedule(context: Context, on: Boolean, hour: Int, replace: Boolean) {
        try {
            val wm = WorkManager.getInstance(context)
            if (!on) {
                wm.cancelUniqueWork(WORK)
                return
            }
            val delay = Nudges.delayToNextMs(hour, ZonedDateTime.now())
            val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            val policy = if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP
            wm.enqueueUniquePeriodicWork(WORK, policy, request)
        } catch (e: Exception) {
            // WorkManager unavailable: no reminders, the rest of the app works.
        }
    }

    /** Posts today's notifications for every user, each kind at most once a day. */
    suspend fun run(context: Context, c: AppContainer) {
        val s = c.settings.current()
        if (!s.streakReminders && !s.rewardNotifications) return
        if (!Notifier.allowed(context)) return
        val zone = c.rewards.zone()
        val today = c.rewards.today()
        val profiles = c.repo.profiles()
        val grips = TrainingRepository.gripSets(c.repo.allGrips())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = today.toString()
        for (p in profiles) {
            val g = Achievements.compute(c.repo.log(p.id), today, zone, grips)
            val nudges = Nudges.daily(g, zone, s.streakReminders, s.rewardNotifications, s.seenBadges[p.id].orEmpty())
            for (n in nudges) {
                val kind = when (n) {
                    is Nudge.KeepStreak -> KIND_STREAK
                    is Nudge.Unlocked -> KIND_UNLOCKED
                    is Nudge.WeekRecap -> KIND_WEEK
                }
                val key = "${p.id}:$kind"
                if (prefs.getString(key, null) == stamp) continue
                val t = texts(context, n)
                Notifier.post(context, (p.id * 10 + kind).toInt(), t.channel, t.title, t.body, p.name.takeIf { profiles.size > 1 })
                prefs.edit().putString(key, stamp).apply()
            }
        }
    }

    private class Texts(val channel: String, val title: String, val body: String)

    private fun texts(context: Context, n: Nudge): Texts {
        val r = context.resources
        return when (n) {
            is Nudge.KeepStreak -> Texts(
                Notifier.CHANNEL_STREAK,
                r.getQuantityString(R.plurals.notif_streak_title, n.days, n.days),
                context.getString(R.string.notif_streak_text),
            )
            is Nudge.Unlocked -> {
                val one = n.badges.singleOrNull()
                val title = if (one != null) {
                    context.getString(R.string.notif_badge_title, context.getString(badgeNameRes(one)))
                } else {
                    r.getQuantityString(R.plurals.notif_badges_title, n.badges.size, n.badges.size)
                }
                val what = if (one != null) {
                    context.getString(badgeDescRes(one))
                } else {
                    n.badges.joinToString(", ") { context.getString(badgeNameRes(it)) }
                }
                val looks = if (n.looks.isEmpty()) {
                    ""
                } else {
                    " " + context.getString(R.string.notif_look_unlocked, n.looks.joinToString(", ") { context.getString(lookNameRes(it)) })
                }
                Texts(Notifier.CHANNEL_REWARDS, title, what + looks)
            }
            is Nudge.WeekRecap -> {
                val week = context.getString(
                    R.string.notif_week_text,
                    r.getQuantityString(R.plurals.n_sessions, n.sessions, n.sessions),
                    r.getQuantityString(R.plurals.n_pulls, n.pulls, n.pulls),
                    fmtTut(n.tutSec),
                )
                val streak = if (n.streakDays > 0) " " + r.getQuantityString(R.plurals.notif_week_streak, n.streakDays, n.streakDays) else ""
                Texts(Notifier.CHANNEL_REWARDS, context.getString(R.string.notif_week_title), week + streak)
            }
        }
    }
}

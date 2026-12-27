package com.chindec.trainer.data

import com.chindec.trainer.domain.Achievements
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.SessionRewards
import java.time.LocalDate
import java.time.ZoneId

/** Streaks, badges and looks of each user, all worked out from the saved history. */
class RewardsRepository(private val repo: TrainingRepository, private val settings: SettingsRepository) {
    fun zone(): ZoneId = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now(zone())

    suspend fun snapshot(profileId: Long, today: LocalDate = today()): Gamification =
        Achievements.compute(repo.log(profileId), today, zone(), TrainingRepository.gripSets(repo.allGrips()))

    /**
     * What the session just saved earned, against [before] (taken before saving). The badges it
     * shows count as seen.
     */
    suspend fun afterSave(profileId: Long, before: Gamification): SessionRewards {
        val after = snapshot(profileId, before.today)
        val seen = settings.current().seenBadges[profileId].orEmpty()
        val rewards = Achievements.rewards(before, after, seen, zone())
        markSeen(profileId, rewards.newBadges)
        return rewards
    }

    suspend fun markSeen(profileId: Long, badges: Collection<Badge>) {
        if (badges.isEmpty()) return
        settings.update { s ->
            val seen = s.seenBadges[profileId].orEmpty()
            val keys = badges.map { it.key }
            if (seen.containsAll(keys)) s else s.copy(seenBadges = s.seenBadges + (profileId to (seen + keys)))
        }
    }

    suspend fun setLook(profileId: Long, look: Look) {
        settings.update { it.copy(looks = it.looks + (profileId to look.key)) }
    }
}

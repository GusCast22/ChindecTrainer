package com.chindec.trainer.data

import com.chindec.trainer.domain.ExportRow
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.StrengthMath
import kotlinx.coroutines.flow.Flow

class TrainingRepository(db: AppDatabase) {
    private val profileDao = db.profileDao()
    private val gripDao = db.gripDao()
    private val routineDao = db.routineDao()
    private val sessionDao = db.sessionDao()

    // Profiles
    fun observeProfiles(): Flow<List<ProfileEntity>> = profileDao.observeAll()
    suspend fun addProfile(name: String, bodyWeightKg: Double): Long =
        profileDao.insert(ProfileEntity(name = name, bodyWeightKg = bodyWeightKg))
    suspend fun updateProfile(p: ProfileEntity) = profileDao.update(p)
    suspend fun deleteProfile(p: ProfileEntity) = profileDao.delete(p)

    // Grips
    fun observeGrips(): Flow<List<GripEntity>> = gripDao.observeActive()
    suspend fun allGrips(): List<GripEntity> = gripDao.getAll()
    suspend fun addGrip(g: GripEntity): Long = gripDao.insert(g)
    suspend fun updateGrip(g: GripEntity) = gripDao.update(g)

    // Routines
    fun observeRoutines(): Flow<List<RoutineEntity>> = routineDao.observeAll()
    fun observeAllSteps(): Flow<List<RoutineStepEntity>> = routineDao.observeAllSteps()
    suspend fun routine(id: Long): RoutineEntity? = routineDao.get(id)
    suspend fun steps(routineId: Long): List<RoutineStepEntity> = routineDao.steps(routineId)
    suspend fun saveRoutine(r: RoutineEntity, steps: List<RoutineStepEntity>): Long = routineDao.save(r, steps)
    suspend fun deleteRoutine(id: Long) = routineDao.delete(id)

    // Sessions
    fun observeSessions(): Flow<List<SessionEntity>> = sessionDao.observeAll()
    fun observePulls(): Flow<List<PullEntity>> = sessionDao.observeAllPulls()
    suspend fun createSession(s: SessionEntity): Long = sessionDao.insert(s)
    suspend fun session(id: Long): SessionEntity? = sessionDao.get(id)
    suspend fun updateSession(s: SessionEntity) = sessionDao.update(s)
    suspend fun deleteSession(id: Long) = sessionDao.delete(id)
    suspend fun addPull(p: PullEntity): Long = sessionDao.insertPull(p)
    suspend fun pulls(sessionId: Long): List<PullEntity> = sessionDao.pulls(sessionId)

    /**
     * Latest baseline max per (grip, hand): best TEST peak of the most recent test session that
     * contains that grip/hand.
     */
    suspend fun latestBaselines(profileId: Long): Map<Pair<Long, Hand>, Double> {
        val result = HashMap<Pair<Long, Hand>, Double>()
        val chosenSession = HashMap<Pair<Long, Hand>, Long>()
        for (p in sessionDao.testPullsForProfile(profileId)) {
            val key = p.gripId to Hand.fromCode(p.hand)
            val sessionId = chosenSession.getOrPut(key) { p.sessionId }
            if (sessionId == p.sessionId) result[key] = maxOf(result[key] ?: 0.0, p.peakKg)
        }
        return result
    }

    suspend fun ensureSeeded(settings: SettingsRepository) {
        if (profileDao.count() == 0) {
            val id = profileDao.insert(ProfileEntity(name = "Me", bodyWeightKg = 70.0))
            settings.update { it.copy(activeProfileId = id) }
        }
        if (gripDao.count() == 0) SeedData.grips.forEach { gripDao.insert(it) }
        if (routineDao.count() == 0) {
            val ids = gripDao.getAll().associate { it.name to it.id }
            if (ids.keys.containsAll(listOf(SeedData.HALF_CRIMP, SeedData.OPEN_HAND, SeedData.THREE_FINGER))) {
                routineDao.save(SeedData.routine, SeedData.routineSteps(ids))
            }
        }
    }

    suspend fun exportRows(): List<ExportRow> {
        val sessions = sessionDao.getAll().associateBy { it.id }
        val pulls = sessionDao.getAllPulls()
        val asym = sessionAsymmetry(pulls)
        return pulls.mapNotNull { p ->
            val s = sessions[p.sessionId] ?: return@mapNotNull null
            ExportRow(
                timestampMs = p.timestamp,
                profile = s.profileName,
                sessionType = s.type,
                routine = s.routineName,
                grip = p.gripName,
                hand = p.hand,
                setType = p.setType,
                setIndex = p.setIndex,
                bodyWeightKg = s.bodyWeightKg,
                peakKg = p.peakKg,
                avgKg = p.avgKg,
                peakPctBw = StrengthMath.pctBodyWeight(p.peakKg, s.bodyWeightKg),
                avgPctBw = StrengthMath.pctBodyWeight(p.avgKg, s.bodyWeightKg),
                targetKg = p.targetKg,
                asymmetryPct = asym[p.sessionId to p.gripId],
                rampSec = p.rampSec,
                holdSec = p.holdSec,
                freshness = s.freshness,
                pain = s.painStatus,
                notes = s.notes,
            )
        }
    }

    companion object {
        /** (sessionId, gripId) → L/R asymmetry % using the best peak of each hand in that session. */
        fun sessionAsymmetry(pulls: List<PullEntity>): Map<Pair<Long, Long>, Double> =
            pulls.groupBy { it.sessionId to it.gripId }.mapNotNull { (key, list) ->
                val l = list.filter { it.hand == Hand.LEFT.code }.maxOfOrNull { it.peakKg }
                val r = list.filter { it.hand == Hand.RIGHT.code }.maxOfOrNull { it.peakKg }
                if (l == null || r == null) null else StrengthMath.asymmetryPct(l, r)?.let { key to it }
            }.toMap()
    }
}

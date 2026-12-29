package com.chindec.trainer.data

import androidx.room.withTransaction
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Baselines
import com.chindec.trainer.domain.ExportRow
import com.chindec.trainer.domain.GripSets
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.PullLog
import com.chindec.trainer.domain.SessionLog
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StrengthMath
import com.chindec.trainer.domain.TestPull
import com.chindec.trainer.domain.TrainingLog
import com.chindec.trainer.domain.enumOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class TrainingRepository(private val db: AppDatabase) {
    private val profileDao = db.profileDao()
    private val gripDao = db.gripDao()
    private val routineDao = db.routineDao()
    private val sessionDao = db.sessionDao()

    // Profiles
    fun observeProfiles(): Flow<List<ProfileEntity>> = profileDao.observeAll()
    suspend fun profiles(): List<ProfileEntity> = profileDao.getAll()
    suspend fun profile(id: Long): ProfileEntity? = profileDao.get(id)
    suspend fun addProfile(name: String, bodyWeightKg: Double): Long =
        profileDao.insert(ProfileEntity(name = name, bodyWeightKg = bodyWeightKg))
    suspend fun updateProfile(p: ProfileEntity) = profileDao.update(p)
    suspend fun deleteProfile(p: ProfileEntity) = db.withTransaction {
        sessionDao.deleteForProfile(p.id)
        profileDao.delete(p)
    }

    // Grips
    fun observeGrips(): Flow<List<GripEntity>> = gripDao.observeActive()
    fun observeAllGrips(): Flow<List<GripEntity>> = gripDao.observeAll()
    suspend fun allGrips(): List<GripEntity> = gripDao.getAll()
    suspend fun grip(id: Long): GripEntity? = gripDao.get(id)
    suspend fun addGrip(g: GripEntity): Long = gripDao.insert(g)
    suspend fun updateGrip(g: GripEntity) = gripDao.update(g)

    // Routines
    fun observeRoutines(): Flow<List<RoutineEntity>> = routineDao.observeAll()
    fun observeAllSteps(): Flow<List<RoutineStepEntity>> = routineDao.observeAllSteps()
    suspend fun routine(id: Long): RoutineEntity? = routineDao.get(id)
    suspend fun steps(routineId: Long): List<RoutineStepEntity> = routineDao.steps(routineId)
    suspend fun saveRoutine(r: RoutineEntity, steps: List<RoutineStepEntity>): Long = routineDao.save(r, steps)
    suspend fun deleteRoutine(id: Long) = routineDao.deleteWithSteps(id)

    /** Copies a routine (typically a read-only preset) into a new editable one. */
    suspend fun duplicateRoutine(id: Long, name: String, description: String): Long? {
        routineDao.get(id) ?: return null
        val steps = routineDao.steps(id)
        return routineDao.save(RoutineEntity(name = name, description = description, isPreset = false), steps)
    }

    // Sessions
    fun observeSessions(profileId: Long): Flow<List<SessionEntity>> = sessionDao.observeForProfile(profileId)
    fun observePulls(profileId: Long): Flow<List<PullEntity>> = sessionDao.observePullsForProfile(profileId)
    fun observeSession(id: Long): Flow<SessionEntity?> = sessionDao.observe(id)

    /** One user's saved sessions and their pulls, for comparisons (their numbers, not their curves). */
    suspend fun pastSessions(profileId: Long): List<PastSession> =
        pastSessionsOf(sessionDao.sessionsForProfile(profileId), sessionDao.pullsForProfile(profileId))
    suspend fun createSession(s: SessionEntity): Long = sessionDao.insert(s)
    suspend fun session(id: Long): SessionEntity? = sessionDao.get(id)
    suspend fun updateSession(s: SessionEntity) = sessionDao.update(s)
    suspend fun deleteSession(id: Long) = sessionDao.delete(id)
    suspend fun addPull(p: PullEntity): Long = sessionDao.insertPull(p)
    suspend fun deletePull(id: Long) = sessionDao.deletePull(id)
    suspend fun pullCount(sessionId: Long): Int = sessionDao.pullCount(sessionId)
    suspend fun pulls(sessionId: Long): List<PullEntity> = sessionDao.pulls(sessionId)

    /** Saves a finished session and its pulls atomically. */
    suspend fun saveSession(s: SessionEntity, pulls: List<PullEntity>): Long = db.withTransaction {
        val id = sessionDao.insert(s)
        pulls.forEach { sessionDao.insertPull(it.copy(id = 0, sessionId = id)) }
        id
    }

    /** One user's sessions and pulls (no force traces), oldest first: streaks, stats and badges. */
    fun observeLog(profileId: Long): Flow<TrainingLog> =
        combine(sessionDao.observeForProfile(profileId), sessionDao.observePullStats(profileId)) { s, p -> toLog(s, p) }

    suspend fun log(profileId: Long): TrainingLog =
        toLog(sessionDao.sessionsForProfile(profileId), sessionDao.pullStats(profileId))

    // Baselines (per profile)
    fun observeBaselines(profileId: Long): Flow<BaselineSet> =
        sessionDao.observeTestPullsForProfile(profileId).map { Baselines.compute(it.map(::toTestPull)) }

    suspend fun baselines(profileId: Long): BaselineSet =
        Baselines.compute(sessionDao.testPullsForProfile(profileId).map(::toTestPull))

    /** Creates the first profile if there is none. Returns its id, or null when nothing was created. */
    suspend fun ensureProfile(defaultName: String): Long? =
        if (profileDao.count() == 0) profileDao.insert(ProfileEntity(name = defaultName, bodyWeightKg = 70.0)) else null

    /**
     * Inserts missing built-in grips and routines and keeps presets identical to their definition
     * in [SeedData] (a grip's on/off switch is the user's and is left alone). Preset routines that
     * are no longer defined are removed: presets are never edited in place, and saved sessions keep
     * their own copy of the routine name. The v1 default template is removed when untouched, or
     * kept as a normal (editable) routine when the user had changed it.
     */
    suspend fun syncPresets() = db.withTransaction {
        for (g in SeedData.grips) {
            val existing = gripDao.byPresetKey(g.presetKey!!)
            when {
                existing == null -> gripDao.insert(g)
                existing.isPreset && existing.copy(id = 0, archived = false) != g ->
                    gripDao.update(g.copy(id = existing.id, archived = existing.archived))
            }
        }
        val gripIds = gripDao.getAll().mapNotNull { g -> g.presetKey?.let { it to g.id } }.toMap()

        for (r in routineDao.getAll().filter { it.isPreset && it.presetKey != null && SeedData.preset(it.presetKey) == null }) {
            routineDao.deleteWithSteps(r.id)
        }

        for (r in routineDao.getAll().filter { it.isPreset && it.presetKey == null }) {
            val legacy = SeedData.legacyV1Steps(gripIds)
            if (legacy != null && sameSteps(routineDao.steps(r.id), legacy)) {
                routineDao.deleteWithSteps(r.id)
            } else {
                routineDao.update(r.copy(isPreset = false))
            }
        }

        for (p in SeedData.presets) {
            val desired = SeedData.presetSteps(p, gripIds) ?: continue
            val existing = routineDao.byPresetKey(p.key)
            when {
                existing == null ->
                    routineDao.save(RoutineEntity(name = p.name, isPreset = true, presetKey = p.key), desired)
                !existing.isPreset || existing.name != p.name || !sameSteps(routineDao.steps(existing.id), desired) ->
                    routineDao.save(existing.copy(name = p.name, isPreset = true), desired)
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
        fun toTestPull(p: PullEntity) = TestPull(p.sessionId, p.gripId, Hand.fromCode(p.hand), p.peakKg, p.timestamp)

        fun toLog(sessions: List<SessionEntity>, pulls: List<PullStat>): TrainingLog = TrainingLog(
            sessions = sessions.sortedBy { it.startedAt }.map { SessionLog(it.id, it.startedAt, it.bodyWeightKg) },
            pulls = pulls.map {
                PullLog(
                    sessionId = it.sessionId,
                    gripId = it.gripId,
                    hand = Hand.fromCode(it.hand),
                    setType = enumOrNull<SetType>(it.setType),
                    timestamp = it.timestamp,
                    peakKg = it.peakKg,
                    durationSec = it.durationSec,
                    timeInZonePct = it.timeInZonePct,
                )
            },
        )

        /** [toLog] from whole pulls (tests and previews). */
        fun logOf(sessions: List<SessionEntity>, pulls: List<PullEntity>): TrainingLog = toLog(
            sessions,
            pulls.map { PullStat(it.sessionId, it.gripId, it.hand, it.setType, it.timestamp, it.peakKg, it.durationSec, it.timeInZonePct) },
        )

        /** The three main grips and the two-finger ones among [grips], for badges. */
        fun gripSets(grips: List<GripEntity>): GripSets = GripSets(
            main = grips.filter { g -> g.presetKey?.let { it in SeedData.MAIN_GRIPS } == true }.mapTo(HashSet()) { it.id },
            twoFinger = grips.filter { it.fingers <= 2 }.mapTo(HashSet()) { it.id },
        )

        /** (sessionId, gripId) → L/R asymmetry % using the best peak of each hand in that session. */
        fun sessionAsymmetry(pulls: List<PullEntity>): Map<Pair<Long, Long>, Double> =
            pulls.groupBy { it.sessionId to it.gripId }.mapNotNull { (key, list) ->
                val l = list.filter { it.hand == Hand.LEFT.code }.maxOfOrNull { it.peakKg }
                val r = list.filter { it.hand == Hand.RIGHT.code }.maxOfOrNull { it.peakKg }
                if (l == null || r == null) null else StrengthMath.asymmetryPct(l, r)?.let { key to it }
            }.toMap()
    }
}

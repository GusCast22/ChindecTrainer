package com.chindec.trainer.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY name")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): ProfileEntity?

    @Query("SELECT * FROM profiles ORDER BY name")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Insert
    suspend fun insert(p: ProfileEntity): Long

    @Update
    suspend fun update(p: ProfileEntity)

    @Delete
    suspend fun delete(p: ProfileEntity)
}

@Dao
interface GripDao {
    @Query("SELECT * FROM grips WHERE archived = 0 ORDER BY sortOrder, name")
    fun observeActive(): Flow<List<GripEntity>>

    @Query("SELECT * FROM grips ORDER BY sortOrder, name")
    suspend fun getAll(): List<GripEntity>

    @Query("SELECT * FROM grips ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<GripEntity>>

    @Query("SELECT COUNT(*) FROM grips")
    suspend fun count(): Int

    @Query("SELECT * FROM grips WHERE presetKey = :key LIMIT 1")
    suspend fun byPresetKey(key: String): GripEntity?

    @Query("SELECT * FROM grips WHERE id = :id")
    suspend fun get(id: Long): GripEntity?

    @Insert
    suspend fun insert(g: GripEntity): Long

    @Update
    suspend fun update(g: GripEntity)
}

@Dao
abstract class RoutineDao {
    @Query("SELECT * FROM routines ORDER BY isPreset DESC, name")
    abstract fun observeAll(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines WHERE id = :id")
    abstract suspend fun get(id: Long): RoutineEntity?

    @Query("SELECT COUNT(*) FROM routines")
    abstract suspend fun count(): Int

    @Query("SELECT * FROM routines")
    abstract suspend fun getAll(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE presetKey = :key LIMIT 1")
    abstract suspend fun byPresetKey(key: String): RoutineEntity?

    @Query("SELECT * FROM routine_steps WHERE routineId = :routineId ORDER BY orderIndex")
    abstract suspend fun steps(routineId: Long): List<RoutineStepEntity>

    @Query("SELECT * FROM routine_steps ORDER BY routineId, orderIndex")
    abstract fun observeAllSteps(): Flow<List<RoutineStepEntity>>

    @Insert
    abstract suspend fun insert(r: RoutineEntity): Long

    @Update
    abstract suspend fun update(r: RoutineEntity)

    @Query("DELETE FROM routines WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert
    abstract suspend fun insertSteps(steps: List<RoutineStepEntity>)

    @Query("DELETE FROM routine_steps WHERE routineId = :routineId")
    abstract suspend fun deleteSteps(routineId: Long)

    /** Deletes a routine and its steps (not relying on the foreign-key cascade being enabled). */
    @Transaction
    open suspend fun deleteWithSteps(id: Long) {
        deleteSteps(id)
        delete(id)
    }

    @Transaction
    open suspend fun save(routine: RoutineEntity, steps: List<RoutineStepEntity>): Long {
        val id = if (routine.id == 0L) insert(routine) else routine.id.also { update(routine) }
        deleteSteps(id)
        insertSteps(steps.mapIndexed { i, s -> s.copy(id = 0, routineId = id, orderIndex = i) })
        return id
    }
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(s: SessionEntity): Long

    @Update
    suspend fun update(s: SessionEntity)

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun get(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observe(id: Long): Flow<SessionEntity?>

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM sessions WHERE profileId = :profileId")
    suspend fun deleteForProfile(profileId: Long)

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startedAt")
    suspend fun getAll(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE profileId = :profileId ORDER BY startedAt DESC")
    fun observeForProfile(profileId: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE profileId = :profileId ORDER BY startedAt")
    suspend fun sessionsForProfile(profileId: Long): List<SessionEntity>

    @Query(
        "SELECT p.sessionId AS sessionId, p.gripId AS gripId, p.hand AS hand, p.setType AS setType, " +
            "p.timestamp AS timestamp, p.peakKg AS peakKg, p.durationSec AS durationSec, " +
            "p.timeInZonePct AS timeInZonePct FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId ORDER BY p.timestamp",
    )
    fun observePullStats(profileId: Long): Flow<List<PullStat>>

    @Query(
        "SELECT p.sessionId AS sessionId, p.gripId AS gripId, p.hand AS hand, p.setType AS setType, " +
            "p.timestamp AS timestamp, p.peakKg AS peakKg, p.durationSec AS durationSec, " +
            "p.timeInZonePct AS timeInZonePct FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId ORDER BY p.timestamp",
    )
    suspend fun pullStats(profileId: Long): List<PullStat>

    @Insert
    suspend fun insertPull(p: PullEntity): Long

    @Query("DELETE FROM pulls WHERE id = :id")
    suspend fun deletePull(id: Long)

    @Query("SELECT COUNT(*) FROM pulls WHERE sessionId = :sessionId")
    suspend fun pullCount(sessionId: Long): Int

    @Query(
        "SELECT p.* FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId ORDER BY p.timestamp",
    )
    fun observePullsForProfile(profileId: Long): Flow<List<PullEntity>>

    @Query(
        "SELECT p.* FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId ORDER BY p.timestamp",
    )
    suspend fun pullsForProfile(profileId: Long): List<PullEntity>

    @Query(
        "SELECT p.* FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId AND p.setType = 'TEST' ORDER BY p.timestamp DESC",
    )
    fun observeTestPullsForProfile(profileId: Long): Flow<List<PullEntity>>

    @Query("SELECT * FROM pulls WHERE sessionId = :sessionId ORDER BY timestamp")
    suspend fun pulls(sessionId: Long): List<PullEntity>

    @Query("SELECT * FROM pulls ORDER BY timestamp")
    fun observeAllPulls(): Flow<List<PullEntity>>

    @Query("SELECT * FROM pulls ORDER BY timestamp")
    suspend fun getAllPulls(): List<PullEntity>

    @Query(
        "SELECT p.* FROM pulls p JOIN sessions s ON p.sessionId = s.id " +
            "WHERE s.profileId = :profileId AND p.setType = 'TEST' ORDER BY p.timestamp DESC",
    )
    suspend fun testPullsForProfile(profileId: Long): List<PullEntity>
}

/** A pull without its force trace: what streaks, stats and badges read (not a table). */
data class PullStat(
    val sessionId: Long,
    val gripId: Long,
    val hand: String,
    val setType: String,
    val timestamp: Long,
    val peakKg: Double,
    val durationSec: Double,
    val timeInZonePct: Double?,
)

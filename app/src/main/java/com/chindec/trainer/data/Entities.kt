package com.chindec.trainer.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bodyWeightKg: Double,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "grips")
data class GripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val localName: String = "",
    val fingers: Int = 4,
    val edgeMm: Int = 20,
    val description: String = "",
    val isPreset: Boolean = false,
    val sortOrder: Int = 100,
    val archived: Boolean = false,
    /** Stable key of built-in grips ("half_crimp", …); null for user grips. */
    val presetKey: String? = null,
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val isPreset: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Stable key of built-in routines (see SeedData.presets); null for user routines. */
    val presetKey: String? = null,
)

@Entity(
    tableName = "routine_steps",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("routineId")],
)
data class RoutineStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val orderIndex: Int,
    val gripId: Long,
    /** [com.chindec.trainer.domain.SetType] name. */
    val setType: String,
    val sets: Int,
    val targetPctLow: Double,
    val targetPctHigh: Double,
    /** Optional per-set progression, e.g. "40,60,80". */
    val progressionPct: String = "",
    val manualMaxKg: Double? = null,
    val rampSec: Double = 1.5,
    val holdSec: Double = 7.0,
    val restSec: Int = 120,
    val switchSec: Int = 20,
    /** [com.chindec.trainer.domain.HandSequence] name. */
    val handSequence: String = "WEAKER_FIRST",
    /** Repetitions per hand-set (intermittent protocols, e.g. 10 s on / 6 s off). */
    @ColumnInfo(defaultValue = "1") val repsPerSet: Int = 1,
    /** "Off" time between repetitions inside a set. */
    @ColumnInfo(defaultValue = "3") val repRestSec: Int = 3,
)

@Entity(tableName = "sessions", indices = [Index("profileId")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val profileName: String,
    /** [com.chindec.trainer.domain.SessionType] name. */
    val type: String,
    val routineId: Long? = null,
    val routineName: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long? = null,
    val bodyWeightKg: Double,
    val freshness: String? = null,
    val painStatus: String? = null,
    val notes: String = "",
    val loadFactor: Double = 1.0,
)

@Entity(
    tableName = "pulls",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("gripId")],
)
data class PullEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val gripId: Long,
    val gripName: String,
    /** "L" or "R". */
    val hand: String,
    /** [com.chindec.trainer.domain.SetType] name. */
    val setType: String,
    val setIndex: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val peakKg: Double,
    val avgKg: Double,
    val durationSec: Double,
    val rampSec: Double? = null,
    val holdSec: Double? = null,
    val targetKg: Double? = null,
    val targetPctLow: Double? = null,
    val targetPctHigh: Double? = null,
    val timeInZonePct: Double? = null,
    val sampleCount: Int = 0,
    val sampleRateHz: Double = 0.0,
    /** Optional raw telemetry summary: force trace downsampled to ~10 Hz, "kg;kg;...". */
    val traceSummary: String? = null,
)

package com.chindec.trainer.data

import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.MaxTestProtocol
import com.chindec.trainer.domain.SetType

/**
 * Built-in grips and routines. Presets are kept in sync with these definitions on every launch
 * (see [TrainingRepository.syncPresets]); users customize a copy. All training presets assume a
 * warm-up was done first ([WARMUP]).
 *
 * The protocols adapt published two-hand hangboard studies to one-hand no-hang pulls on a 20 mm
 * edge, alternating hands so the rest between pulls with the same hand matches the studies:
 *  - Devise et al. 2022, Front Sports Act Living 4:862782 (F100 / F80 / F60, 10 s on : 6 s off).
 *  - López-Rivera & González-Badillo 2019, J Hum Kinet 66:183–195 (max vs intermittent hangs).
 *  - Gilmore et al. 2024, Sports Med Open 10:125 (Max Hangs 10 s @ 85–95 %; "Abrahangs" ~40 % 10:20).
 */
object SeedData {
    // Grip keys (also used by the v1 → v2 migration: do not change).
    const val HALF_CRIMP = "half_crimp"
    const val OPEN_HAND = "open_hand"
    const val THREE_FINGER = "three_finger_drag"

    // Routine keys.
    const val MAX_TEST = "max_test"
    const val WARMUP = "warmup"
    const val MAX_HOLDS = "max_holds_10s"
    const val STRENGTH = "strength_3grips"
    const val INTERMITTENT = "intermittent_80"
    const val ENDURANCE = "endurance_60"
    const val LIGHT = "light_40"

    val grips = listOf(
        GripEntity(
            name = "Half Crimp", localName = "Semiarqueo", fingers = 4, edgeMm = 20,
            description = "4 fingers, 20 mm edge, PIP ~90°, thumb free", isPreset = true, sortOrder = 0,
            presetKey = HALF_CRIMP,
        ),
        GripEntity(
            name = "Open-Hand Extension", localName = "Extensión", fingers = 4, edgeMm = 20,
            description = "4 fingers, 20 mm edge, passive open hand", isPreset = true, sortOrder = 1,
            presetKey = OPEN_HAND,
        ),
        GripEntity(
            name = "3-Finger Drag", localName = "Tridedo extensión", fingers = 3, edgeMm = 20,
            description = "Index–middle–ring, 20 mm edge, open hand, no pinky", isPreset = true, sortOrder = 2,
            presetKey = THREE_FINGER,
        ),
    )

    data class PresetStep(
        val gripKey: String,
        val setType: SetType,
        val sets: Int,
        val low: Double,
        val high: Double,
        val rampSec: Double,
        val holdSec: Double,
        val restSec: Int,
        val switchSec: Int,
        val progression: String = "",
        val handSequence: HandSequence = HandSequence.WEAKER_FIRST,
        val repsPerSet: Int = 1,
        val repRestSec: Int = 3,
    )

    /** [name] is the English title stored in the database; the UI shows a localized title by key. */
    data class Preset(val key: String, val name: String, val steps: List<PresetStep>)

    private val allGrips = listOf(HALF_CRIMP, OPEN_HAND, THREE_FINGER)

    val presets: List<Preset> = listOf(
        Preset(
            WARMUP, "Specific warm-up",
            allGrips.map {
                PresetStep(
                    it, SetType.WARMUP, sets = 3, low = 40.0, high = 80.0, progression = "40,60,80",
                    rampSec = 1.5, holdSec = 5.0, restSec = 30, switchSec = 15,
                )
            },
        ),
        Preset(
            MAX_TEST, "Max strength test",
            allGrips.map {
                PresetStep(
                    it, SetType.TEST, sets = MaxTestProtocol.ATTEMPTS, low = 100.0, high = 100.0,
                    rampSec = MaxTestProtocol.RAMP_SEC, holdSec = MaxTestProtocol.HOLD_SEC,
                    restSec = MaxTestProtocol.REST_SEC, switchSec = MaxTestProtocol.SWITCH_SEC,
                    handSequence = HandSequence.LEFT_FIRST,
                )
            },
        ),
        Preset(
            MAX_HOLDS, "Max holds 10 s",
            listOf(
                PresetStep(HALF_CRIMP, SetType.WORK, sets = 6, low = 85.0, high = 90.0, rampSec = 1.5, holdSec = 10.0, restSec = 55, switchSec = 50),
            ),
        ),
        Preset(
            STRENGTH, "Strength 80–85% · 3 grips",
            listOf(
                PresetStep(HALF_CRIMP, SetType.WORK, sets = 4, low = 80.0, high = 85.0, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45),
                PresetStep(OPEN_HAND, SetType.WORK, sets = 3, low = 80.0, high = 85.0, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45),
                PresetStep(THREE_FINGER, SetType.WORK, sets = 3, low = 75.0, high = 85.0, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45),
            ),
        ),
        Preset(
            INTERMITTENT, "Intermittent 80% (10:6)",
            listOf(
                PresetStep(
                    HALF_CRIMP, SetType.WORK, sets = 3, low = 75.0, high = 85.0, rampSec = 1.0, holdSec = 9.0,
                    restSec = 180, switchSec = 45, repsPerSet = 6, repRestSec = 6,
                ),
            ),
        ),
        Preset(
            ENDURANCE, "Endurance 60% (10:6)",
            listOf(HALF_CRIMP, OPEN_HAND).map {
                PresetStep(
                    it, SetType.WORK, sets = 1, low = 55.0, high = 65.0, rampSec = 1.0, holdSec = 9.0,
                    restSec = 120, switchSec = 45, repsPerSet = 12, repRestSec = 6,
                )
            },
        ),
        Preset(
            LIGHT, "Light holds 40% (10:20)",
            allGrips.map {
                PresetStep(
                    it, SetType.WORK, sets = 1, low = 35.0, high = 45.0, rampSec = 1.0, holdSec = 9.0,
                    restSec = 30, switchSec = 20, repsPerSet = 3, repRestSec = 20,
                )
            },
        ),
    )

    val presetOrder: List<String> = presets.map { it.key }

    fun preset(key: String?): Preset? = presets.firstOrNull { it.key == key }

    /** Steps of [preset] given grip preset key → grip id, or null if a grip is missing. */
    fun presetSteps(preset: Preset, gripIds: Map<String, Long>): List<RoutineStepEntity>? =
        preset.steps.mapIndexed { i, s ->
            val gripId = gripIds[s.gripKey] ?: return null
            RoutineStepEntity(
                routineId = 0, orderIndex = i, gripId = gripId, setType = s.setType.name, sets = s.sets,
                targetPctLow = s.low, targetPctHigh = s.high, progressionPct = s.progression,
                rampSec = s.rampSec, holdSec = s.holdSec, restSec = s.restSec, switchSec = s.switchSec,
                handSequence = s.handSequence.name, repsPerSet = s.repsPerSet, repRestSec = s.repRestSec,
            )
        }

    // ---- v1 default template, kept only to recognise it when upgrading. ----
    const val LEGACY_V1_NAME = "20 mm No-Hang — Default"

    fun legacyV1Steps(gripIds: Map<String, Long>): List<RoutineStepEntity>? {
        val hc = gripIds[HALF_CRIMP] ?: return null
        val oh = gripIds[OPEN_HAND] ?: return null
        val tf = gripIds[THREE_FINGER] ?: return null
        fun warmup(grip: Long) = RoutineStepEntity(
            routineId = 0, orderIndex = 0, gripId = grip, setType = SetType.WARMUP.name, sets = 3,
            targetPctLow = 40.0, targetPctHigh = 80.0, progressionPct = "40,60,80",
            rampSec = 1.5, holdSec = 5.0, restSec = 45, switchSec = 15, handSequence = HandSequence.WEAKER_FIRST.name,
        )
        fun work(grip: Long, sets: Int, low: Double, high: Double) = RoutineStepEntity(
            routineId = 0, orderIndex = 0, gripId = grip, setType = SetType.WORK.name, sets = sets,
            targetPctLow = low, targetPctHigh = high, rampSec = 1.5, holdSec = 7.0, restSec = 120,
            switchSec = 20, handSequence = HandSequence.WEAKER_FIRST.name,
        )
        return listOf(
            warmup(hc), warmup(oh), warmup(tf),
            work(hc, 4, 80.0, 85.0),
            work(oh, 3, 80.0, 85.0),
            work(tf, 3, 75.0, 85.0),
        )
    }
}

/** Step content without identity, for comparing step lists. */
data class StepSignature(
    val gripId: Long, val setType: String, val sets: Int, val low: Double, val high: Double, val progression: String,
    val manualMaxKg: Double?, val rampSec: Double, val holdSec: Double, val restSec: Int, val switchSec: Int,
    val handSequence: String, val repsPerSet: Int, val repRestSec: Int,
)

fun RoutineStepEntity.signature() = StepSignature(
    gripId, setType, sets, targetPctLow, targetPctHigh, progressionPct.replace(" ", ""), manualMaxKg, rampSec, holdSec,
    restSec, switchSec, handSequence, repsPerSet, repRestSec,
)

fun sameSteps(a: List<RoutineStepEntity>, b: List<RoutineStepEntity>): Boolean =
    a.sortedBy { it.orderIndex }.map { it.signature() } == b.sortedBy { it.orderIndex }.map { it.signature() }

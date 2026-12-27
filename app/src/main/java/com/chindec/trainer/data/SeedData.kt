package com.chindec.trainer.data

import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.MaxTestProtocol
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.WarmupProtocol

/**
 * Built-in grips and routines. Presets are kept in sync with these definitions on every launch
 * (see [TrainingRepository.syncPresets]); users customize a copy. Every training preset assumes a
 * specific warm-up first: the runner adds one by default ([WarmupProtocol]) on the grips that are
 * not warm yet, and the standalone [WARMUP] does it on the main grips before climbing or training.
 *
 * The protocols adapt published two-hand hangboard studies to one-hand no-hang pulls on a 20 mm
 * edge, alternating hands so the rest between pulls with the same hand matches the studies:
 *  - Devise et al. 2022, Front Sports Act Living 4:862782 (F100 / F80 / F60, 10 s on : 6 s off).
 *  - López-Rivera & González-Badillo 2019, J Hum Kinet 66:183–195 (max vs intermittent hangs).
 *  - Gilmore et al. 2024, Sports Med Open 10:125 (Max Hangs 10 s @ 85–95 %; "Abrahangs" ~40 % 10:20,
 *    where two-finger grips get 2 hangs against 6 on four or three fingers).
 * Crimped and two-finger positions load the pulleys far more (Schweizer 2001, J Biomech 34:217–223;
 * Vigouroux et al. 2006, J Biomech 39:2583–2592; 2008, Clin Biomech 23:562–570) and pockets are
 * linked to lumbrical tears (Schweizer 2003, J Hand Surg Br 28:187–189), so full crimp and above all
 * two-finger work get fewer sets and lower intensities than half crimp or the 3-finger drag.
 */
object SeedData {
    // Grip keys (stored in the database: do not change).
    const val HALF_CRIMP = "half_crimp"
    const val FULL_CRIMP = "full_crimp"
    const val THREE_FINGER = "three_finger_drag"
    const val TWO_IM_OPEN = "two_im_open"
    const val TWO_MR_OPEN = "two_mr_open"
    const val TWO_IM_CRIMP = "two_im_crimp"
    const val TWO_MR_CRIMP = "two_mr_crimp"

    /** v1/v2 default, no longer built in: archived on upgrade (history is kept). */
    const val OPEN_HAND = "open_hand"

    // Routine keys.
    const val WARMUP = "specific_warmup"
    const val MAX_TEST = "max_test"
    const val MAX_TEST_TWO = "max_test_two_fingers"
    const val MAX_HOLDS = "max_holds_10s"
    const val STRENGTH = "strength_3grips"
    const val STRENGTH_TWO = "strength_two_fingers"
    const val INTERMITTENT = "intermittent_80"
    const val ENDURANCE = "endurance_60"
    const val LIGHT = "light_40"

    /** v2 standalone warm-up (with the retired open hand): deleted on upgrade, [WARMUP] replaces it. */
    const val RETIRED_WARMUP = "warmup"

    val MAIN_GRIPS = listOf(HALF_CRIMP, FULL_CRIMP, THREE_FINGER)
    val TWO_FINGER_GRIPS = listOf(TWO_IM_OPEN, TWO_MR_OPEN, TWO_IM_CRIMP, TWO_MR_CRIMP)
    /** The standalone warm-up's grips, from the least to the most strain on the pulleys. */
    val WARMUP_GRIPS = listOf(HALF_CRIMP, THREE_FINGER, FULL_CRIMP)

    private fun grip(key: String, name: String, localName: String, fingers: Int, description: String, order: Int) =
        GripEntity(
            name = name, localName = localName, fingers = fingers, edgeMm = 20, description = description,
            isPreset = true, sortOrder = order, presetKey = key,
        )

    val grips = listOf(
        grip(HALF_CRIMP, "Half crimp (4 fingers)", "Semiarqueo (4 dedos)", 4, "4 fingers, 20 mm edge, PIP ~90°, thumb free", 0),
        grip(FULL_CRIMP, "Full crimp", "Arqueo completo", 4, "4 fingers, 20 mm edge, PIP fully flexed, DIP hyperextended", 1),
        grip(THREE_FINGER, "3-finger drag", "Tridedo extensión", 3, "Index–middle–ring, 20 mm edge, open hand, no pinky", 2),
        grip(TWO_IM_OPEN, "2-finger open · index–middle", "Bidedo extensión · índice–corazón", 2, "Index + middle, 20 mm edge, open hand", 3),
        grip(TWO_MR_OPEN, "2-finger open · middle–ring", "Bidedo extensión · corazón–anular", 2, "Middle + ring, 20 mm edge, open hand", 4),
        grip(TWO_IM_CRIMP, "2-finger crimp · index–middle", "Bidedo arqueo · índice–corazón", 2, "Index + middle, 20 mm edge, crimped", 5),
        grip(TWO_MR_CRIMP, "2-finger crimp · middle–ring", "Bidedo arqueo · corazón–anular", 2, "Middle + ring, 20 mm edge, crimped", 6),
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

    private fun test(grip: String) = PresetStep(
        grip, SetType.TEST, sets = MaxTestProtocol.ATTEMPTS, low = 100.0, high = 100.0,
        rampSec = MaxTestProtocol.RAMP_SEC, holdSec = MaxTestProtocol.HOLD_SEC,
        restSec = MaxTestProtocol.REST_SEC, switchSec = MaxTestProtocol.SWITCH_SEC,
        handSequence = HandSequence.LEFT_FIRST,
    )

    /** The runner's specific warm-up on one grip: 5 s pulls per hand at 40 → 60 → 80 %. */
    private fun warmupStep(grip: String) = PresetStep(
        grip, SetType.WARMUP, sets = WarmupProtocol.PROGRESSION.size,
        low = WarmupProtocol.PROGRESSION.first(), high = WarmupProtocol.PROGRESSION.last(),
        rampSec = WarmupProtocol.RAMP_SEC, holdSec = WarmupProtocol.HOLD_SEC,
        restSec = WarmupProtocol.REST_SEC, switchSec = WarmupProtocol.SWITCH_SEC,
        progression = WarmupProtocol.PROGRESSION.joinToString(",") { it.toInt().toString() },
    )

    // Built-in routines pull with both hands back to back (only the countdown between), then rest:
    // each hand gets the same rest as when they alternated with a rest in between.

    /** 10 s max holds, ~2 min between pulls with the same hand (Max Hangs). */
    private fun maxHold(grip: String, sets: Int, low: Double, high: Double) = PresetStep(
        grip, SetType.WORK, sets = sets, low = low, high = high, rampSec = 1.5, holdSec = 10.0, restSec = 105, switchSec = 0,
    )

    /** 7 s strength pulls, ~2 min between pulls with the same hand. */
    private fun strength(grip: String, sets: Int, low: Double, high: Double) = PresetStep(
        grip, SetType.WORK, sets = sets, low = low, high = high, rampSec = 1.5, holdSec = 7.0, restSec = 120, switchSec = 0,
    )

    /**
     * Abrahangs-style 10 s holds alternating hands pull by pull: the countdown before each pull is
     * the only transition, so each hand gets ~10 s on / ~20 s off.
     */
    private fun light(grip: String, pulls: Int) = PresetStep(
        grip, SetType.WORK, sets = pulls, low = 35.0, high = 45.0, rampSec = 1.0, holdSec = 10.0, restSec = 0, switchSec = 0,
    )

    val presets: List<Preset> = listOf(
        Preset(WARMUP, "Specific warm-up", WARMUP_GRIPS.map(::warmupStep)),
        Preset(MAX_TEST, "Max test · main grips", MAIN_GRIPS.map(::test)),
        Preset(MAX_TEST_TWO, "Max test · two fingers", TWO_FINGER_GRIPS.map(::test)),
        Preset(
            MAX_HOLDS, "Max holds 10 s",
            listOf(
                maxHold(HALF_CRIMP, sets = 4, low = 85.0, high = 90.0),
                maxHold(FULL_CRIMP, sets = 2, low = 80.0, high = 85.0),
            ),
        ),
        Preset(
            STRENGTH, "Strength · 3 grips",
            listOf(
                strength(HALF_CRIMP, sets = 3, low = 80.0, high = 85.0),
                strength(FULL_CRIMP, sets = 2, low = 75.0, high = 80.0),
                strength(THREE_FINGER, sets = 3, low = 75.0, high = 85.0),
            ),
        ),
        Preset(
            STRENGTH_TWO, "Two-finger strength",
            listOf(
                strength(TWO_IM_OPEN, sets = 2, low = 70.0, high = 80.0),
                strength(TWO_MR_OPEN, sets = 2, low = 70.0, high = 80.0),
                strength(TWO_IM_CRIMP, sets = 2, low = 65.0, high = 75.0),
                strength(TWO_MR_CRIMP, sets = 2, low = 65.0, high = 75.0),
            ),
        ),
        Preset(
            INTERMITTENT, "Intermittent 80% (10:6)",
            listOf(
                PresetStep(
                    HALF_CRIMP, SetType.WORK, sets = 3, low = 75.0, high = 85.0, rampSec = 1.0, holdSec = 9.0,
                    restSec = 225, switchSec = 0, repsPerSet = 6, repRestSec = 6,
                ),
            ),
        ),
        Preset(
            ENDURANCE, "Endurance 60% (10:6)",
            listOf(HALF_CRIMP, THREE_FINGER).map {
                PresetStep(
                    it, SetType.WORK, sets = 1, low = 55.0, high = 65.0, rampSec = 1.0, holdSec = 9.0,
                    restSec = 165, switchSec = 0, repsPerSet = 12, repRestSec = 6,
                )
            },
        ),
        Preset(
            LIGHT, "Light holds 40% (10:20)",
            listOf(light(HALF_CRIMP, 6), light(THREE_FINGER, 6)) + TWO_FINGER_GRIPS.map { light(it, 2) },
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

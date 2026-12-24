package com.chindec.trainer.data

import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.SetType

object SeedData {
    const val HALF_CRIMP = "Half Crimp"
    const val OPEN_HAND = "Open-Hand Extension"
    const val THREE_FINGER = "3-Finger Drag"

    val grips = listOf(
        GripEntity(
            name = HALF_CRIMP, localName = "Semiarqueo", fingers = 4, edgeMm = 20,
            description = "4 fingers, 20 mm edge, PIP ~90°, thumb free", isPreset = true, sortOrder = 0,
        ),
        GripEntity(
            name = OPEN_HAND, localName = "Extensión", fingers = 4, edgeMm = 20,
            description = "4 fingers, 20 mm edge, passive open hand", isPreset = true, sortOrder = 1,
        ),
        GripEntity(
            name = THREE_FINGER, localName = "Tridedo extensión", fingers = 3, edgeMm = 20,
            description = "Index–middle–ring, 20 mm edge, open hand, no pinky", isPreset = true, sortOrder = 2,
        ),
    )

    val routine = RoutineEntity(
        name = "20 mm No-Hang — Default",
        description = "Specific warm-up (40/60/80% per hand and grip), then work sets of 5–8 s holds " +
            "with a 1–2 s smooth ramp and 2 min rest. Do 3–4 Half Crimp and 2–3 3-Finger Drag sets: " +
            "skip the last set if quality drops.",
        isPreset = true,
    )

    /** Steps for the default template, given grip name → id. */
    fun routineSteps(gripIds: Map<String, Long>): List<RoutineStepEntity> {
        val hc = gripIds.getValue(HALF_CRIMP)
        val oh = gripIds.getValue(OPEN_HAND)
        val tf = gripIds.getValue(THREE_FINGER)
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

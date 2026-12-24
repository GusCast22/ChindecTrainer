package com.chindec.trainer.data

import com.chindec.trainer.domain.HandSequence
import com.chindec.trainer.domain.RoutinePlanner
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.StepSpec
import com.chindec.trainer.domain.enumOrNull

fun RoutineStepEntity.toSpec(gripName: String): StepSpec = StepSpec(
    gripId = gripId,
    gripName = gripName,
    setType = enumOrNull<SetType>(setType) ?: SetType.WORK,
    sets = sets,
    targetPctLow = targetPctLow,
    targetPctHigh = targetPctHigh,
    progressionPct = RoutinePlanner.parseProgression(progressionPct),
    manualMaxKg = manualMaxKg,
    rampSec = rampSec,
    holdSec = holdSec,
    restSec = restSec,
    switchSec = switchSec,
    handSequence = enumOrNull<HandSequence>(handSequence) ?: HandSequence.WEAKER_FIRST,
    repsPerSet = repsPerSet,
    repRestSec = repRestSec,
)

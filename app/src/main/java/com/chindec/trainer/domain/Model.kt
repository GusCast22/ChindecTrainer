package com.chindec.trainer.domain

enum class Hand(val code: String, val label: String) {
    LEFT("L", "Left"),
    RIGHT("R", "Right");

    fun other(): Hand = if (this == LEFT) RIGHT else LEFT

    companion object {
        fun fromCode(code: String?): Hand =
            entries.firstOrNull { it.code == code || it.name == code } ?: LEFT
    }
}

enum class SessionType(val label: String) { TEST("Test"), ROUTINE("Routine") }

enum class SetType(val label: String) {
    TEST("Test"),
    WARMUP("Warm-up"),
    WORK("Work"),
    EXTRA("Extra (weak side)"),
}

enum class Freshness(val label: String) { FRESH("Fresh"), FATIGUED("Fatigued") }

enum class PainStatus(val label: String, val description: String, val advice: String) {
    GREEN(
        "Green",
        "Mild stiffness ≤ 2/10 that fades during the warm-up",
        "Proceed as planned.",
    ),
    AMBER(
        "Amber",
        "Worsens during the warm-up or persists the next day",
        "Reduce load 20–30% or do gentle open-hand extension work only.",
    ),
    RED(
        "Red",
        "Sharp localized A2/A4 pulley pain, swelling or a pop",
        "STOP the session. Do not load the finger and get it assessed.",
    ),
}

enum class HandSequence(val label: String) {
    WEAKER_FIRST("Weaker first"),
    LEFT_FIRST("Left first"),
    RIGHT_FIRST("Right first"),
    LEFT_ONLY("Left only"),
    RIGHT_ONLY("Right only"),
}

/** One force reading. [tMs] is on the SystemClock.elapsedRealtime() time base. */
data class ForceSample(val tMs: Long, val kg: Double)

inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    name?.let { n -> enumValues<T>().firstOrNull { it.name == n } }

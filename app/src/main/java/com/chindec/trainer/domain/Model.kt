package com.chindec.trainer.domain

/** Domain enums carry no UI text: labels live in string resources (English + Spanish). */
enum class Hand(val code: String) {
    LEFT("L"),
    RIGHT("R");

    fun other(): Hand = if (this == LEFT) RIGHT else LEFT

    companion object {
        fun fromCode(code: String?): Hand =
            entries.firstOrNull { it.code == code || it.name == code } ?: LEFT
    }
}

enum class SessionType { TEST, ROUTINE }

enum class SetType { TEST, WARMUP, WORK, EXTRA }

enum class Freshness { FRESH, FATIGUED }

enum class PainStatus { GREEN, AMBER, RED }

enum class HandSequence { WEAKER_FIRST, LEFT_FIRST, RIGHT_FIRST, LEFT_ONLY, RIGHT_ONLY }

/** One force reading. [tMs] is on the SystemClock.elapsedRealtime() time base. */
data class ForceSample(val tMs: Long, val kg: Double)

inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    name?.let { n -> enumValues<T>().firstOrNull { it.name == n } }

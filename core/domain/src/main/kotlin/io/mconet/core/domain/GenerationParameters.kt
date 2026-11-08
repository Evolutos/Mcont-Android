// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Protocol-neutral generation controls supplied for one task.
 *
 * Each field is absent when null. A present number or stop list is stored
 * without checking its range and without substituting zero or an empty list.
 * [stop] keeps the supplied strings and their order, including spaces. This
 * value does not decide whether the numbers are legal; that check is separate.
 */
class GenerationParameters private constructor(
    val temperature: Double?,
    val topP: Double?,
    val maxOutputTokens: Double?,
    val stop: List<String>?,
    val seed: Double?,
) {
    /**
     * Compares present numbers by their raw bits and compares stop text in order.
     */
    override fun equals(other: Any?): Boolean {
        // Null means the field was omitted. A present negative zero is not the
        // same stored number as a present positive zero.
        if (other !is GenerationParameters) {
            return false
        }
        return sameNumber(temperature, other.temperature) &&
            sameNumber(topP, other.topP) &&
            sameNumber(maxOutputTokens, other.maxOutputTokens) &&
            stop == other.stop &&
            sameNumber(seed, other.seed)
    }

    /**
     * Hashes the raw number bits and the stop snapshot.
     */
    override fun hashCode(): Int {
        // Raw bits keep negative zero distinct from zero in the same way as equality.
        return java.util.Objects.hash(
            temperature?.let(java.lang.Double::doubleToRawLongBits),
            topP?.let(java.lang.Double::doubleToRawLongBits),
            maxOutputTokens?.let(java.lang.Double::doubleToRawLongBits),
            stop,
            seed?.let(java.lang.Double::doubleToRawLongBits),
        )
    }

    /**
     * Returns the controls that are present on this value.
     */
    override fun toString(): String {
        // Null fields are shown as null so an omitted control is visible.
        return "GenerationParameters(temperature=$temperature, topP=$topP, " +
            "maxOutputTokens=$maxOutputTokens, stop=$stop, seed=$seed)"
    }

    /**
     * Builds generation controls.
     */
    companion object {
        /**
         * Returns controls that keep every omitted field null.
         *
         * A supplied [stop] list is snapshotted. The numbers are stored as
         * given, including values that a later check may reject.
         */
        operator fun invoke(
            temperature: Double? = null,
            topP: Double? = null,
            maxOutputTokens: Double? = null,
            stop: List<String>? = null,
            seed: Double? = null,
        ): GenerationParameters {
            // copyOf detaches a present stop list from a list the caller can still modify.
            return GenerationParameters(
                temperature,
                topP,
                maxOutputTokens,
                stop?.let { sequences -> java.util.List.copyOf(sequences) },
                seed,
            )
        }
    }
}

/**
 * Returns whether two optional numbers are both absent or have the same raw bits.
 */
private fun sameNumber(
    left: Double?,
    right: Double?,
): Boolean {
    // Absence matches only absence. Raw bits distinguish negative zero from zero.
    if (left == null || right == null) {
        return left == null && right == null
    }
    return java.lang.Double.doubleToRawLongBits(left) == java.lang.Double.doubleToRawLongBits(right)
}

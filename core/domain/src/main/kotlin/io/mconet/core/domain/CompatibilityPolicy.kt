// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Compatibility strategy selected for one interaction.
 *
 * The companion constants are the standard strategies. [parse] also accepts
 * any other legal [OpenIdentifier]. An unrecognized strategy is stored as
 * itself. This value does not rewrite numbers, drop fields, or choose a
 * default; a caller that omits a strategy is handled by the runtime.
 */
@JvmInline
value class CompatibilityPolicy private constructor(
    val mode: OpenIdentifier,
) {
    /**
     * Strategy text stored in the mode identifier.
     */
    val value: String
        get() {
            // The text is the identifier value, unchanged.
            return mode.value
        }

    /**
     * Constants and factories for [CompatibilityPolicy].
     */
    companion object {
        /** Reject a value the selected protocol cannot send unchanged. */
        val strict: CompatibilityPolicy = fromTrusted("strict")

        /** Keep values the protocol can send, and record the ones it cannot. */
        val compatible: CompatibilityPolicy = fromTrusted("compatible")

        /** Keep the interaction moving when a value cannot be sent unchanged. */
        val permissive: CompatibilityPolicy = fromTrusted("permissive")

        /**
         * Returns the strategy for [value], or `null` when it is not an open identifier.
         */
        fun parse(value: String): CompatibilityPolicy? {
            // Strategies outside the standard three remain distinct values.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return CompatibilityPolicy(identifier)
        }

        /**
         * Returns the strategy for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): CompatibilityPolicy {
            // Standard names and extension names share this check.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not a compatibility policy." }
            return parsed
        }

        /**
         * Wraps a strategy name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): CompatibilityPolicy {
            // A broken standard name fails at initialization.
            return of(value)
        }
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Status identity of a parsed or assembled model output.
 *
 * The companion constants are the standard statuses. [parse] also accepts any
 * other legal [OpenIdentifier]. An unrecognized status is not rewritten to
 * [unknown]. Finish-reason mapping uses these constants later and is not part
 * of this type.
 */
@JvmInline
value class OutputStatus private constructor(
    val identifier: OpenIdentifier,
) {
    /**
     * Status text stored in the identifier.
     */
    val value: String
        get() {
            // The text is the identifier value, unchanged.
            return identifier.value
        }

    /**
     * Constants and factories for [OutputStatus].
     */
    companion object {
        /** The model finished the requested output. */
        val completed: OutputStatus = fromTrusted("completed")

        /** The model needs the caller to run a tool or another action. */
        val requiresAction: OutputStatus = fromTrusted("requires_action")

        /** The output stopped before it was complete. */
        val incomplete: OutputStatus = fromTrusted("incomplete")

        /** The model refused the request. */
        val refused: OutputStatus = fromTrusted("refused")

        /** The output was removed by a content filter. */
        val filtered: OutputStatus = fromTrusted("filtered")

        /** The caller cancelled the interaction. */
        val cancelled: OutputStatus = fromTrusted("cancelled")

        /** The interaction failed. */
        val failed: OutputStatus = fromTrusted("failed")

        /** No standard status applies. */
        val unknown: OutputStatus = fromTrusted("unknown")

        /**
         * Returns the status for [value], or `null` when it is not an open identifier.
         */
        fun parse(value: String): OutputStatus? {
            // Statuses outside the standard list remain distinct values.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return OutputStatus(identifier)
        }

        /**
         * Returns the status for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): OutputStatus {
            // Mapping code and trusted extension names share this check.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not an output status." }
            return parsed
        }

        /**
         * Wraps a status name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): OutputStatus {
            // A broken standard name fails at initialization.
            return of(value)
        }
    }
}

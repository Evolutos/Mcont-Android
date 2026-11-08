// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Execution mode of one interaction.
 *
 * The companion constants are the standard modes. [parse] also accepts any
 * other legal [OpenIdentifier]. An unrecognized mode is stored as itself and
 * is not rewritten to [unary] or [serverStream]. The mode does not select a
 * transport or start a stream.
 */
@JvmInline
value class InteractionMode private constructor(
    val identifier: OpenIdentifier,
) {
    /**
     * Mode text stored in the identifier.
     */
    val value: String
        get() {
            // The text is the identifier value, unchanged.
            return identifier.value
        }

    /**
     * Constants and factories for [InteractionMode].
     */
    companion object {
        /** One request produces one complete response. */
        val unary: InteractionMode = fromTrusted("unary")

        /** The service writes a stream of text that the caller reads. */
        val serverStream: InteractionMode = fromTrusted("server_stream")

        /**
         * Returns the mode for [value], or `null` when it is not an open identifier.
         */
        fun parse(value: String): InteractionMode? {
            // Modes outside the standard pair remain distinct values.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return InteractionMode(identifier)
        }

        /**
         * Returns the mode for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): InteractionMode {
            // Standard names and extension names share this check.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not an interaction mode." }
            return parsed
        }

        /**
         * Wraps a mode name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): InteractionMode {
            // A broken standard name fails at initialization.
            return of(value)
        }
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Pipeline stage in which a diagnostic or failure was produced.
 *
 * The companion constants are the eight stages the runtime may produce.
 * [parse] also accepts any other legal [OpenIdentifier], so an integration can
 * record a stage this SDK does not define. The stored text is not rewritten,
 * and a different case is a different phase.
 */
@JvmInline
value class InteractionPhase private constructor(
    val identifier: OpenIdentifier,
) {
    /**
     * Phase text stored in the identifier.
     *
     * This is the wire and diagnostic spelling, including underscores.
     */
    val value: String
        get() {
            // The identifier already validated the text. This property does not
            // trim or change case.
            return identifier.value
        }

    /**
     * Constants and factories for [InteractionPhase].
     */
    companion object {
        /** Request and component validation stage. */
        val validation: InteractionPhase = fromTrusted("validation")

        /** Component and service resolution stage. */
        val resolution: InteractionPhase = fromTrusted("resolution")

        /** Protocol planning stage. */
        val planning: InteractionPhase = fromTrusted("planning")

        /** Payload encoding stage. */
        val encoding: InteractionPhase = fromTrusted("encoding")

        /** Authorization stage, before the model request is sent. */
        val authorization: InteractionPhase = fromTrusted("authorization")

        /** Model or artifact transport stage. */
        val transport: InteractionPhase = fromTrusted("transport")

        /** Payload decoding stage. */
        val decoding: InteractionPhase = fromTrusted("decoding")

        /** Parsed-response stage. */
        val responseParsing: InteractionPhase = fromTrusted("response_parsing")

        /**
         * Returns the phase for [value], or `null` when it is not an open identifier.
         *
         * A value does not have to be one of the eight constants.
         */
        fun parse(value: String): InteractionPhase? {
            // Reuse the identifier grammar. There is no second phase allowlist.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return InteractionPhase(identifier)
        }

        /**
         * Returns the phase for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): InteractionPhase {
            // Known stage names and trusted extension names share this factory.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not an interaction phase." }
            return parsed
        }

        /**
         * Wraps a stage name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): InteractionPhase {
            // of fails closed if a standard name ever violates the identifier grammar.
            return of(value)
        }
    }
}

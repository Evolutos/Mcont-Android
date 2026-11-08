// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Outcome of one transport attempt, separate from the HTTP status code.
 *
 * [success], [serviceError], and [transportError] are the outcomes the runtime
 * produces. [parse] also accepts another legal [OpenIdentifier] so a transport
 * can report an outcome this SDK does not define. The text is not rewritten.
 */
@JvmInline
value class TransportOutcome private constructor(
    val identifier: OpenIdentifier,
) {
    /**
     * Outcome text stored in the identifier.
     */
    val value: String
        get() {
            // The identifier text is already the outcome spelling.
            return identifier.value
        }

    /**
     * Constants and factories for [TransportOutcome].
     */
    companion object {
        /** The transport received a successful response. */
        val success: TransportOutcome = fromTrusted("success")

        /** The transport received an HTTP response that is not a 2xx success. */
        val serviceError: TransportOutcome = fromTrusted("service_error")

        /** The transport failed before a usable HTTP response was available. */
        val transportError: TransportOutcome = fromTrusted("transport_error")

        /**
         * Returns the outcome for [value], or `null` when it is not an open identifier.
         */
        fun parse(value: String): TransportOutcome? {
            // An extension outcome stays distinct from the three standard constants.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return TransportOutcome(identifier)
        }

        /**
         * Returns the outcome for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): TransportOutcome {
            // Standard outcomes and trusted extension names share this check.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not a transport outcome." }
            return parsed
        }

        /**
         * Wraps an outcome name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): TransportOutcome {
            // A broken standard name fails at initialization.
            return of(value)
        }
    }
}

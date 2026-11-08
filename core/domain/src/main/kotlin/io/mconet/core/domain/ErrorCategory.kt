// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * High-level classification of a model interaction failure.
 *
 * The companion constants are the standard categories. [parse] also accepts any
 * other legal [OpenIdentifier], so an unknown category is stored instead of
 * being replaced with [unknown]. Comparison is case-sensitive and does not trim.
 */
@JvmInline
value class ErrorCategory private constructor(
    val identifier: OpenIdentifier,
) {
    /**
     * Category text stored in the identifier.
     */
    val value: String
        get() {
            // The identifier grammar has already accepted the text.
            return identifier.value
        }

    /**
     * Constants and factories for [ErrorCategory].
     */
    companion object {
        /** The request itself is invalid. */
        val invalidRequest: ErrorCategory = fromTrusted("invalid_request")

        /** A component is configured in a way the SDK cannot use. */
        val invalidComponentConfiguration: ErrorCategory = fromTrusted("invalid_component_configuration")

        /** The requested feature is outside the active contract. */
        val unsupportedFeature: ErrorCategory = fromTrusted("unsupported_feature")

        /** The service rejected the credential or authentication material. */
        val authentication: ErrorCategory = fromTrusted("authentication")

        /** The credential is recognized but is not allowed to perform the call. */
        val permission: ErrorCategory = fromTrusted("permission")

        /** The service applied a rate limit. */
        val rateLimit: ErrorCategory = fromTrusted("rate_limit")

        /** The service filtered the content. */
        val contentFilter: ErrorCategory = fromTrusted("content_filter")

        /** The request exceeded the service context length. */
        val contextLength: ErrorCategory = fromTrusted("context_length")

        /** The call exceeded a deadline or transport timeout. */
        val timeout: ErrorCategory = fromTrusted("timeout")

        /** The caller cancelled the interaction. */
        val cancelled: ErrorCategory = fromTrusted("cancelled")

        /** The failure happened in network transport. */
        val network: ErrorCategory = fromTrusted("network")

        /** A payload could not be serialized. */
        val serialization: ErrorCategory = fromTrusted("serialization")

        /** A payload could not be deserialized. */
        val deserialization: ErrorCategory = fromTrusted("deserialization")

        /** The peer violated the selected protocol. */
        val protocol: ErrorCategory = fromTrusted("protocol")

        /** The model service reported a failure. */
        val modelService: ErrorCategory = fromTrusted("model_service")

        /** The failure has no more specific standard category. */
        val unknown: ErrorCategory = fromTrusted("unknown")

        /**
         * Returns the category for [value], or `null` when it is not an open identifier.
         *
         * A category outside the standard constants is preserved.
         */
        fun parse(value: String): ErrorCategory? {
            // Unknown categories stay intact. Only the identifier grammar can reject text.
            val identifier = OpenIdentifier.parse(value) ?: return null
            return ErrorCategory(identifier)
        }

        /**
         * Returns the category for [value].
         *
         * @throws IllegalArgumentException when [value] is not an open identifier.
         */
        fun of(value: String): ErrorCategory {
            // Standard names and trusted extension names use the same check.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not an error category." }
            return parsed
        }

        /**
         * Wraps a category name that is a known-legal open identifier.
         */
        private fun fromTrusted(value: String): ErrorCategory {
            // A broken standard name fails at initialization instead of being stored.
            return of(value)
        }
    }
}

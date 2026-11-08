// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Technical record produced while an interaction is processed.
 *
 * [code], [severity], [phase], and [message] are always present. [path],
 * [serviceId], and [details] are absent when the producer has nothing to say
 * for that field. [details] is a [JsonValue], so the record cannot hold a
 * platform object or a [SecretValue]. A diagnostic does not carry an error
 * category. The message is for a developer reading the record, and the strings
 * are stored as supplied.
 */
data class Diagnostic(
    val code: String,
    val severity: Severity,
    val phase: InteractionPhase,
    val message: String,
    val path: String? = null,
    val serviceId: OpenIdentifier? = null,
    val details: JsonValue? = null,
) {
    /**
     * Importance of a diagnostic.
     *
     * [value] is the stored spelling. There is no fourth severity.
     */
    enum class Severity(
        val value: String,
    ) {
        /**
         * The record is informational.
         *
         * The spelling is `info`.
         */
        Info("info"),

        /**
         * The record is a warning.
         *
         * The spelling is `warning`.
         */
        Warning("warning"),

        /**
         * The record describes an error.
         *
         * The spelling is `error`.
         */
        Error("error"),
    }
}

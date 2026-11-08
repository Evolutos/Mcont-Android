// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Sensitive text that ordinary conversion cannot reveal.
 *
 * The plaintext stays in a private property. There is no public getter, no
 * data-class `copy`, and no `componentN`. Equality and hashing stay on object
 * identity, so two values that hold the same plaintext are not equal and their
 * hash is not derived from that plaintext. [toString] and string templates
 * produce [REDACTED] and do not read the plaintext.
 *
 * The type does not promise that the JVM has erased the plaintext. It also has
 * no kotlinx serializer. Callers that must read the text use [expose] and keep
 * the revealed text inside the authorization operation that needs it.
 */
class SecretValue private constructor(
    private val value: String,
) {
    /**
     * Passes the plaintext to [consumer] and returns that call's result.
     *
     * The consumer runs once and synchronously. A thrown exception propagates
     * unchanged. The wrapper does not store the result.
     */
    fun <T> expose(consumer: (String) -> T): T {
        // Hand the private text only to the caller-supplied function. This
        // method does not log, copy the result, or catch a consumer failure.
        return consumer(value)
    }

    /**
     * Returns the redacted marker.
     *
     * The marker does not depend on the plaintext. Logging and string templates
     * use this method.
     */
    override fun toString(): String {
        // Return the shared constant. Reading the private property here would
        // put plaintext on the path used by logs and exceptions.
        return REDACTED
    }

    /**
     * Wraps sensitive text.
     */
    companion object {
        /**
         * Marker used by every implicit representation of a secret.
         *
         * The spelling is the cross-SDK redaction token.
         */
        const val REDACTED: String = "[REDACTED]"

        /**
         * Wraps [value] without copying it into a public property.
         *
         * Any string, including an empty string, can be a secret. The text is
         * not trimmed.
         */
        fun of(value: String): SecretValue {
            // String is immutable, so retaining the caller's instance does not
            // give the caller a setter. The property stays private.
            return SecretValue(value)
        }
    }
}

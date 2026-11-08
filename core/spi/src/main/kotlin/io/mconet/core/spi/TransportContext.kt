// Copyright © 2026 Mcont.

package io.mconet.core.spi

import kotlin.time.Instant

/**
 * Limits that apply to one transport call.
 *
 * [deadline] is the instant after which the call is due, and it is absent when
 * null. [maxResponseBodyBytes] is the positive safe-integer ceiling for the
 * response body. The context does not carry a credential, a request body, or a
 * cancellation signal.
 */
class TransportContext private constructor(
    val deadline: Instant?,
    val maxResponseBodyBytes: Long,
) {
    init {
        // The ceiling is the caller's override of the response-body limit.
        require(isPositiveSafeInteger(maxResponseBodyBytes)) {
            "The response body limit must be a positive safe integer."
        }
    }

    /**
     * Compares the deadline and the body ceiling.
     */
    override fun equals(other: Any?): Boolean {
        // A missing deadline matches only another missing deadline.
        if (other !is TransportContext) {
            return false
        }
        return deadline == other.deadline && maxResponseBodyBytes == other.maxResponseBodyBytes
    }

    /**
     * Hashes the deadline and the body ceiling.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(deadline, maxResponseBodyBytes)
    }

    /**
     * Returns the deadline and the body ceiling.
     */
    override fun toString(): String {
        // The description has no credential and no request body.
        return "TransportContext(deadline=$deadline, maxResponseBodyBytes=$maxResponseBodyBytes)"
    }

    /**
     * Builds one transport context.
     */
    companion object {
        /**
         * Returns a context for [deadline] and [maxResponseBodyBytes].
         *
         * A null [deadline] means the caller did not set one.
         *
         * @throws IllegalArgumentException when [maxResponseBodyBytes] is not a
         * positive safe integer.
         */
        operator fun invoke(
            deadline: Instant?,
            maxResponseBodyBytes: Long,
        ): TransportContext {
            // The constructor checks the ceiling before the context is stored.
            return TransportContext(deadline, maxResponseBodyBytes)
        }
    }
}

/**
 * Largest magnitude that remains a JSON safe integer.
 */
private const val MAX_SAFE_INTEGER: Long = 9007199254740991L

/**
 * Returns whether [value] is a positive safe integer.
 */
private fun isPositiveSafeInteger(value: Long): Boolean {
    // Zero and a count past the safe-integer span are not a response ceiling.
    return value > 0L && value <= MAX_SAFE_INTEGER
}

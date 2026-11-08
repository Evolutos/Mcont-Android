// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ServiceAccess
import kotlin.time.Instant

/**
 * Limits and components for one interaction.
 *
 * A null [mode], [policy], ceiling, [monitor], [deadline], [releaseResponse],
 * or [releaseContext] means this call omitted that value. [components] uses
 * null slots for omission. [serviceAccessOverride] replaces lower access layers
 * when it is present. A supplied ceiling must be a positive safe integer. This
 * value does not choose a reader, capture a raw response, or install a default
 * policy. The runtime calls [releaseResponse] after a send is attempted and
 * [releaseContext] when the call ends, including after a decode failure.
 */
data class InteractionOptions(
    /** Mode for this call, when the caller supplied one. */
    val mode: InteractionMode? = null,
    /** Component slots that override the client for this call. */
    val components: RuntimeComponents = RuntimeComponents(),
    /** Access layer above the request, when the caller supplied one. */
    val serviceAccessOverride: ServiceAccess? = null,
    /** Compatibility strategy for this call, when the caller supplied one. */
    val policy: CompatibilityPolicy? = null,
    /** Response body ceiling for this call, when the caller supplied one. */
    val maxResponseBodyBytes: Long? = null,
    /** Streaming error body ceiling for this call, when the caller supplied one. */
    val maxStreamingErrorBodyBytes: Long? = null,
    /** Frame ceiling for this call, when the caller supplied one. */
    val maxFrameBytes: Long? = null,
    /** Observer for this call, when the caller supplied one. */
    val monitor: Monitor? = null,
    /** Absolute deadline for this call, when the caller supplied one. */
    val deadline: Instant? = null,
    /** Releases the response after send, including when decoding fails. */
    val releaseResponse: (suspend () -> Unit)? = null,
    /** Releases the call context when the interaction ends. */
    val releaseContext: (suspend () -> Unit)? = null,
) {
    init {
        // A null ceiling keeps the SDK default. A present ceiling must be a positive safe integer.
        require(maxResponseBodyBytes == null || isPositiveSafeInteger(maxResponseBodyBytes)) {
            "The response body limit must be a positive safe integer."
        }
        require(maxStreamingErrorBodyBytes == null || isPositiveSafeInteger(maxStreamingErrorBodyBytes)) {
            "The streaming error body limit must be a positive safe integer."
        }
        require(maxFrameBytes == null || isPositiveSafeInteger(maxFrameBytes)) {
            "The frame limit must be a positive safe integer."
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
    // Zero and a count past the safe-integer span are not a call ceiling.
    return value > 0L && value <= MAX_SAFE_INTEGER
}

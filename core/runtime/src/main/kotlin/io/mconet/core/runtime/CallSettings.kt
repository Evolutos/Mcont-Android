// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ResponseByteLimits
import io.mconet.core.spi.InteractionOptions
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Mode, policy, byte ceilings, and deadline resolved for one call.
 *
 * A missing mode uses the entry default. A missing policy uses
 * [CompatibilityPolicy.compatible]. A missing ceiling uses [ResponseByteLimits].
 * An already due deadline is rejected here and is not stored.
 */
internal class CallSettings(
    /** Mode later stages must use. */
    val mode: InteractionMode,
    /** Compatibility strategy for this call. */
    val policy: CompatibilityPolicy,
    /** Maximum bytes accepted for one unary response body. */
    val maxResponseBodyBytes: Long,
    /** Maximum bytes collected from a streaming error body. */
    val maxStreamingErrorBodyBytes: Long,
    /** Maximum bytes accepted for one streaming frame. */
    val maxFrameBytes: Long,
    /** Absolute deadline, when the caller supplied one that is still ahead. */
    val deadline: Instant?,
)

/**
 * Resolves call settings and rejects a deadline that is already due.
 *
 * The target and the task are not read. A future deadline is returned unchanged.
 *
 * @throws ModelInteractionException when [options] has a deadline that is not still ahead.
 */
internal fun resolveCallSettings(
    options: InteractionOptions,
    defaultMode: InteractionMode,
): CallSettings {
    // Each missing field keeps its own default. One supplied ceiling does not change the others.
    val deadline = options.deadline
    if (deadline != null && deadline <= Clock.System.now()) {
        throw ModelInteractionException(expiredDeadline())
    }
    return CallSettings(
        mode = options.mode ?: defaultMode,
        policy = options.policy ?: CompatibilityPolicy.compatible,
        maxResponseBodyBytes = options.maxResponseBodyBytes ?: ResponseByteLimits.MAX_RESPONSE_BODY_BYTES,
        maxStreamingErrorBodyBytes =
            options.maxStreamingErrorBodyBytes ?: ResponseByteLimits.MAX_STREAMING_ERROR_BODY_BYTES,
        maxFrameBytes = options.maxFrameBytes ?: ResponseByteLimits.MAX_FRAME_BYTES,
        deadline = deadline,
    )
}

/**
 * Returns the timeout recorded when a deadline is already due.
 *
 * The message does not include the deadline instant.
 */
internal fun expiredDeadline(): ModelInteractionError {
    // The code distinguishes a deadline from caller cancellation. No model request was sent.
    return ModelInteractionError(
        code = DEADLINE_EXCEEDED,
        category = ErrorCategory.timeout,
        phase = InteractionPhase.transport,
        message = "The interaction deadline has expired.",
    )
}

/**
 * Stable code for a deadline that is already due.
 *
 * This is the same code the transport uses when a deadline aborts a call. It is
 * not caller cancellation.
 */
private const val DEADLINE_EXCEEDED: String = "timeout"

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ResponseByteLimits
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock

/**
 * Resolves steps 1 through 4 of one interaction and does not send it.
 *
 * The request is normalized first. [options] then supplies the mode, the
 * compatibility strategy, and any byte ceiling the caller set. A missing mode
 * uses [defaultMode]. A missing strategy uses [CompatibilityPolicy.compatible].
 * A missing ceiling uses [ResponseByteLimits]. The request target and task stay
 * on the request and are not replaced from [clientConfiguration].
 *
 * An already cancelled caller stops with [kotlinx.coroutines.CancellationException].
 * A deadline that is already due stops with a timeout error. Neither path sends
 * a model request. A future deadline is kept for the later transport context.
 *
 * @throws ModelInteractionException when the request structure is invalid or the deadline has expired.
 * @throws kotlinx.coroutines.CancellationException when the caller is already cancelled.
 */
suspend fun execute(
    request: ModelRequest,
    options: InteractionOptions,
    defaultMode: InteractionMode,
    clientConfiguration: ModelClientConfiguration = ModelClientConfiguration(),
): PreparedInteraction {
    // An already cancelled caller stops before validation or any later send.
    coroutineContext.ensureActive()
    val normalizedRequest =
        when (val normalized = normalizeInteractionRequest(request)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(normalized.error)
            is ProcessingResult.Success -> normalized.value
        }
    // Cancellation during the structural check still stops before a model request.
    coroutineContext.ensureActive()

    // Mode, policy, and ceilings are call settings. They do not rewrite the target or task.
    val mode = options.mode ?: defaultMode
    val policy = options.policy ?: CompatibilityPolicy.compatible
    val maxResponseBodyBytes = options.maxResponseBodyBytes ?: ResponseByteLimits.MAX_RESPONSE_BODY_BYTES
    val maxStreamingErrorBodyBytes =
        options.maxStreamingErrorBodyBytes ?: ResponseByteLimits.MAX_STREAMING_ERROR_BODY_BYTES
    val maxFrameBytes = options.maxFrameBytes ?: ResponseByteLimits.MAX_FRAME_BYTES
    val deadline = options.deadline
    if (deadline != null && deadline <= Clock.System.now()) {
        throw ModelInteractionException(expiredDeadline())
    }
    return PreparedInteraction(
        request = normalizedRequest,
        sourceRequest = request,
        mode = mode,
        policy = policy,
        maxResponseBodyBytes = maxResponseBodyBytes,
        maxStreamingErrorBodyBytes = maxStreamingErrorBodyBytes,
        maxFrameBytes = maxFrameBytes,
        deadline = deadline,
        clientConfiguration = clientConfiguration,
        options = options,
    )
}

/**
 * Returns the timeout recorded when a deadline is already due.
 *
 * The message does not include the deadline instant.
 */
private fun expiredDeadline(): ModelInteractionError {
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

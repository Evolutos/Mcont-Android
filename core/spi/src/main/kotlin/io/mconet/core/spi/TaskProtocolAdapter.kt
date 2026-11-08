// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor

/**
 * Protocol adapter selected for one target, task, and mode.
 *
 * [supports] reports whether this adapter can handle that combination.
 * [preparePlan] returns an execution plan and does not send a request.
 * [buildRequest] returns an unencoded payload paired with a plan.
 * [parseResponse] returns parsed task facts and does not assemble a model output.
 * [parseError] returns the interaction error read from an error payload.
 * The interface does not provide an implementation.
 */
interface TaskProtocolAdapter : RuntimeComponent {
    /**
     * Returns whether this adapter handles [target], [task], and [mode].
     */
    fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean

    /**
     * Returns the execution plan for [request] under [mode] and [policy].
     *
     * The result is a plan or a failure. This method does not encode or send.
     */
    fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan>

    /**
     * Returns the unencoded payload produced from [request] and [plan].
     */
    fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan>

    /**
     * Returns the task facts read from [payload] and [metadata].
     *
     * The result is not a model output.
     */
    fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse>

    /**
     * Returns the interaction error read from [payload] and [metadata].
     */
    fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError
}

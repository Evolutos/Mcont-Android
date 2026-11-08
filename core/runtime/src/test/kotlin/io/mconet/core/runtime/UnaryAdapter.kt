// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata

/**
 * Adapter that records the payload passed to parse and returns a scripted result.
 *
 * [supports] accepts the call. [preparePlan] and [buildRequest] return [plan].
 * [parseResponse] records the payload and returns [parsed], or [responseFailure]
 * when that error is present. [parseError] records the payload and returns [failure].
 */
internal class UnaryAdapter(
    private val plan: ProtocolExecutionPlan,
    private val parsed: ParsedTaskResponse,
    private val failure: ModelInteractionError,
    private val responseFailure: ModelInteractionError? = null,
) : TaskProtocolAdapter {
    /** Payloads received by [parseResponse], in call order. */
    val responsePayloads: MutableList<ErasedRuntimeValue> = mutableListOf()

    /** Payloads received by [parseError], in call order. */
    val errorPayloads: MutableList<ErasedRuntimeValue> = mutableListOf()

    /**
     * Identity of this unary test adapter.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.unary",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Accepts the call.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // The test selects this adapter directly, so support does not consult a table.
        return true
    }

    /**
     * Returns [plan].
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The plan is the validated plan. This call does not send.
        return ProcessingResult.Success(plan)
    }

    /**
     * Returns an unencoded payload paired with [plan].
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The returned plan is the argument. Encoding happens after this call.
        return ProcessingResult.Success(
            ProtocolRequestPlan(ErasedRuntimeValue(plan.requestTypeId, "payload"), plan),
        )
    }

    /**
     * Records [payload] and returns the scripted parse or [responseFailure].
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // The record shows which decoder output reached the adapter.
        responsePayloads += payload
        val failed = responseFailure
        if (failed != null) {
            return ProcessingResult.Failure(failed)
        }
        return ProcessingResult.Success(parsed)
    }

    /**
     * Records [payload] and returns [failure].
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // The record shows that the error decoder output was parsed, not the success output.
        errorPayloads += payload
        return failure
    }
}

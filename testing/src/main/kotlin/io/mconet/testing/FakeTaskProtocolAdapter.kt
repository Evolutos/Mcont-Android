// Copyright © 2026 Mcont.

package io.mconet.testing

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
 * Adapter whose support flag and scripted results are fixed at construction.
 *
 * [supports] returns the configured flag and does not rewrite the target, task,
 * or mode. The other operations return the scripted plan, parse, or error.
 * This adapter does not send a request or assemble a model output.
 */
class FakeTaskProtocolAdapter(
    private val supported: Boolean,
    private val plan: ProtocolExecutionPlan,
    private val parsed: ParsedTaskResponse,
    private val failure: ModelInteractionError,
) : TaskProtocolAdapter {
    /**
     * Identity of this test adapter.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the configured support flag.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // The flag is the whole answer. The call is not matched against a protocol table.
        return supported
    }

    /**
     * Returns the scripted plan.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The plan is returned without a network call. The request is not modified.
        return ProcessingResult.Success(plan)
    }

    /**
     * Returns an unencoded payload paired with [plan].
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The returned plan is the argument instance. The payload is not encoded.
        return ProcessingResult.Success(
            ProtocolRequestPlan(
                ErasedRuntimeValue(plan.requestTypeId, "payload"),
                plan,
            ),
        )
    }

    /**
     * Returns the scripted parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // The parse is the configured facts. No model output is assembled.
        return ProcessingResult.Success(parsed)
    }

    /**
     * Returns the scripted interaction error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // The error is the configured record. The payload is not reclassified.
        return failure
    }
}

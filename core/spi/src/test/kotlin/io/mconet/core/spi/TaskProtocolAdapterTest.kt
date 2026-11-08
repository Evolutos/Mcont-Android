// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TransportOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Checks that an adapter reports support and returns the planned value types.
 */
class TaskProtocolAdapterTest {
    /**
     * Accepts one target, task, and mode, and returns the supplied plan and parse.
     */
    @Test
    fun returnsPlansAndParsedFactsForASupportedCall() {
        val adapter = FixedAdapter(supported = true)
        val target = sampleTarget()
        val task = TaskDescriptor(OpenIdentifier.of("conversation.generate"))
        val request = ModelRequest(target, ConversationTask(task))
        val plan = samplePlan()

        val prepared = adapter.preparePlan(request, InteractionMode.unary, CompatibilityPolicy.compatible)
        val built = adapter.buildRequest(request, plan)
        val parsed =
            adapter.parseResponse(
                ErasedRuntimeValue(OpenIdentifier.of("protocol.openai.chat-response"), "body"),
                TransportResponseMetadata(TransportOutcome.success, 200),
            )
        val error =
            adapter.parseError(
                ErasedRuntimeValue(OpenIdentifier.of("json.value"), "error"),
                TransportResponseMetadata(TransportOutcome.serviceError, 400),
            )

        // Support is the adapter's answer. The plan and parse are returned without a model output.
        assertTrue(adapter.supports(target, task, InteractionMode.unary))
        assertEquals(plan, assertIs<ProcessingResult.Success<ProtocolExecutionPlan>>(prepared).value)
        assertEquals(plan, assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(built).value.executionPlan)
        assertEquals("parsed", assertIs<ProcessingResult.Success<ParsedTaskResponse>>(parsed).value.text)
        assertEquals("invalid_response_payload", error.code)
    }

    /**
     * Reports that another mode is outside the adapter.
     */
    @Test
    fun reportsAnUnsupportedMode() {
        val adapter = FixedAdapter(supported = false)

        // The false result is the adapter's own decision.
        assertFalse(
            adapter.supports(
                sampleTarget(),
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                InteractionMode.serverStream,
            ),
        )
    }
}

/**
 * Adapter that stores one support answer and fixed results.
 */
private class FixedAdapter(
    private val supported: Boolean,
) : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.fixed",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // The stored answer is independent of the arguments.
        return supported
    }

    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The plan is returned as a success and is not sent.
        return ProcessingResult.Success(samplePlan())
    }

    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The payload stays an erased value paired with the supplied plan.
        return ProcessingResult.Success(
            ProtocolRequestPlan(
                ErasedRuntimeValue(plan.requestTypeId, "payload"),
                plan,
            ),
        )
    }

    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // The text is a parsed fact. No model output is assembled.
        return ProcessingResult.Success(ParsedTaskResponse("parsed"))
    }

    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // The error is the record returned to the caller.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }
}

/**
 * Returns a target whose service, protocol, and model stay separate.
 */
private fun sampleTarget(): ModelTarget {
    // The three identities are distinct so the adapter receives a real target.
    return ModelTarget(
        serviceId = OpenIdentifier.of("service.chat"),
        protocolId = OpenIdentifier.of("openai.chat.completions"),
        modelName = "gpt-4",
    )
}

/**
 * Returns one execution plan for the adapter test.
 */
private fun samplePlan(): ProtocolExecutionPlan {
    // The plan is a value the adapter can return without encoding it.
    return ProtocolExecutionPlan(
        method = "POST",
        path = "/v1/chat",
        primaryMediaType = "application/json",
        structuredSuffix = "json",
        requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
        successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
        errorTypeId = OpenIdentifier.of("json.value"),
        capabilities = emptySet(),
        bodySigningMode = "none",
    )
}

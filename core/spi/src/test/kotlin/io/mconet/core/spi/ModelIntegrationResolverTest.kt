// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Checks that an integration resolver returns an adapter result.
 */
class ModelIntegrationResolverTest {
    /**
     * Returns the adapter supplied for the target, task, and mode.
     */
    @Test
    fun returnsTheAdapterForTheRequestedCall() {
        val adapter = UnusedAdapter()
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-4",
            )
        val task = TaskDescriptor(OpenIdentifier.of("conversation.generate"))
        val resolver = FixedIntegrationResolver(adapter)
        val resolved = resolver.resolve(target, task, InteractionMode.unary)

        // The success carries the adapter. The resolver does not ask it to plan or send.
        assertSame(adapter, assertIs<ProcessingResult.Success<TaskProtocolAdapter>>(resolved).value)
    }
}

/**
 * Resolver that returns one adapter for every call.
 */
private class FixedIntegrationResolver(
    private val adapter: TaskProtocolAdapter,
) : ModelIntegrationResolver {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "integration.fixed",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun resolve(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): ProcessingResult<TaskProtocolAdapter> {
        // These three facts are the selection input. The result is the adapter, not a plan.
        require(target.protocolId.value == "openai.chat.completions")
        require(task.type.value == "conversation.generate")
        require(mode == InteractionMode.unary)
        return ProcessingResult.Success(adapter)
    }
}

/**
 * Adapter stored by the resolver test. Its operations are not part of resolution.
 */
private class UnusedAdapter : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.unused",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // Resolution already finished before support would be asked again.
        error("The resolver test does not ask the adapter for support.")
    }

    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // Planning is a later stage. The resolver only returns the adapter.
        error("The resolver test does not plan a request.")
    }

    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // Encoding input is not produced during resolution.
        error("The resolver test does not build a request.")
    }

    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // A response is not available while the adapter is being selected.
        error("The resolver test does not parse a response.")
    }

    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // An error payload is not available while the adapter is being selected.
        error("The resolver test does not parse an error.")
    }
}

// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ModelIntegrationResolver
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * One chat binding selected by protocol and task type.
 *
 * [protocol] and [task] form the key. The model name is not part of it.
 * [adapter] is returned for unary and server stream. A second binding with
 * the same key is rejected when the resolver is created.
 */
internal class ChatBinding(
    val protocol: OpenIdentifier,
    val task: OpenIdentifier,
    val adapter: TaskProtocolAdapter,
)

/**
 * Returns a resolver for [bindings].
 *
 * Two bindings with the same protocol and task fail before any call. The
 * model name is not a key. A call matches when its protocol, task type, and
 * text mode equal one binding. Anything else is
 * [ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION].
 */
internal fun chatIntegrationResolver(bindings: List<ChatBinding>): ModelIntegrationResolver {
    // The key check runs at creation. A later call does not scan for duplicates again.
    val keys = bindings.map { binding -> binding.protocol to binding.task }
    require(keys.size == keys.toSet().size) {
        "An integration binding key is duplicated."
    }
    return ChatIntegrationResolver(bindings)
}

/**
 * Resolver that returns the one adapter stored for a matching binding.
 *
 * [resolve] does not prepare a plan, encode a payload, or send. The model
 * name is not read.
 */
private class ChatIntegrationResolver(
    private val bindings: List<ChatBinding>,
) : ModelIntegrationResolver {
    /**
     * Identity of the chat binding resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "openai-chat-integration-resolver",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns the adapter whose protocol and task match [target] and [task].
     *
     * Unary and server stream both match. Another mode does not. The model
     * name is ignored.
     */
    override fun resolve(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): ProcessingResult<TaskProtocolAdapter> {
        // One key can serve both text modes. A different mode is not a second binding.
        val textMode = mode == InteractionMode.unary || mode == InteractionMode.serverStream
        val match =
            if (textMode) {
                bindings.firstOrNull { binding ->
                    binding.protocol == target.protocolId && binding.task == task.type
                }
            } else {
                null
            }
        if (match == null) {
            return ProcessingResult.Failure(unmatchedBinding())
        }
        return ProcessingResult.Success(match.adapter)
    }
}

/**
 * Returns the failure for a call that selected no binding.
 *
 * The message does not include the protocol, model name, or request text.
 */
private fun unmatchedBinding(): ModelInteractionError {
    // Resolution is where the binding table is consulted. No plan is prepared.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION,
        category = ErrorCategory.unsupportedFeature,
        phase = InteractionPhase.resolution,
        message = "No integration binding matches the protocol, task, and mode.",
    )
}

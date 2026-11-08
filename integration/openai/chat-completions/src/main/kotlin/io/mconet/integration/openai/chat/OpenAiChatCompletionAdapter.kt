// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.MessageRequestMapper
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata

/**
 * Chat-completions adapter.
 *
 * Each method delegates to the matching chat function. [messageRequestMapper]
 * replaces only the message list when it is supplied. A server-stream plan
 * carries [STREAM_CAPABILITY] so the later build can set `stream` without
 * receiving the mode again.
 */
class OpenAiChatCompletionAdapter(
    private val messageRequestMapper: MessageRequestMapper? = null,
) : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = ADAPTER_NAME,
            version = ADAPTER_VERSION,
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
            requestTypeId = OpenIdentifier.of(CHAT_REQUEST_TYPE),
            responseTypeId = OpenIdentifier.of(CHAT_RESPONSE_TYPE),
        )

    /**
     * Returns whether this adapter handles [target], [task], and [mode].
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean = supportsOpenAiChatCompletion(target, task, mode)

    /**
     * Returns the chat plan for [request].
     *
     * Server stream adds [STREAM_CAPABILITY]. Other fields come from the planner.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        val prepared = prepareOpenAiChatCompletionPlan(request, mode, policy)
        if (prepared !is ProcessingResult.Success || mode != InteractionMode.serverStream) {
            return prepared
        }
        return ProcessingResult.Success(streamPlan(prepared.value))
    }

    /**
     * Returns the unencoded body for [request] and [plan].
     *
     * The returned plan is [plan]. A mapper replaces only the messages.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        val stream = plan.capabilities.any { capability -> capability.value == STREAM_CAPABILITY }
        val mode = if (stream) InteractionMode.serverStream else InteractionMode.unary
        return buildOpenAiChatCompletionRequest(request, plan, mode, messageRequestMapper)
    }

    /**
     * Returns the parsed success body.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> = parseOpenAiChatCompletionResponse(payload, metadata)

    /**
     * Returns the classified error body.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError = parseOpenAiChatCompletionError(payload, metadata)

    /**
     * Returns [plan] with the server-stream capability added.
     *
     * The other planned fields stay as they were.
     */
    private fun streamPlan(plan: ProtocolExecutionPlan): ProtocolExecutionPlan =
        ProtocolExecutionPlan(
            method = plan.method,
            path = plan.path,
            primaryMediaType = plan.primaryMediaType,
            structuredSuffix = plan.structuredSuffix,
            requestTypeId = plan.requestTypeId,
            successTypeId = plan.successTypeId,
            errorTypeId = plan.errorTypeId,
            capabilities = plan.capabilities + OpenIdentifier.of(STREAM_CAPABILITY),
            bodySigningMode = plan.bodySigningMode,
        )

    private companion object {
        const val ADAPTER_NAME: String = "openai-chat-completion-adapter"
        const val ADAPTER_VERSION: String = "1.0.0"
        const val CHAT_REQUEST_TYPE: String = "protocol.openai.chat-request"
        const val CHAT_RESPONSE_TYPE: String = "protocol.openai.chat-response"
        const val STREAM_CAPABILITY: String = "server_stream"
    }
}

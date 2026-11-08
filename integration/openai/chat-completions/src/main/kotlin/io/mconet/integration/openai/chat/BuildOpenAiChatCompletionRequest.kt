// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.GenerationParameters
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ToolDeclaration
import io.mconet.core.domain.duplicateToolDeclaration
import io.mconet.core.domain.validateGenerationParameters
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.MessageRequestMapper
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan

/**
 * Returns the unencoded chat-completions body for [request].
 *
 * The body contains `model`, `messages`, present generation fields, declared
 * tools, and `stream`. [mode] sets `stream` to true only for server stream.
 * A null [messageRequestMapper] uses the default image URL messages. A mapper
 * replaces only that message list. [plan] is returned as the same instance.
 * This function does not encode, authorize, or send.
 */
fun buildOpenAiChatCompletionRequest(
    request: ModelRequest,
    plan: ProtocolExecutionPlan,
    mode: InteractionMode,
    messageRequestMapper: MessageRequestMapper? = null,
): ProcessingResult<ProtocolRequestPlan> =
    when (val messages = resolveMessages(request, messageRequestMapper)) {
        is ProcessingResult.Failure -> messages
        is ProcessingResult.Success -> withMessages(request, plan, mode, messages.value)
    }

/**
 * Returns the request plan after tools and generation fields are accepted.
 */
private fun withMessages(
    request: ModelRequest,
    plan: ProtocolExecutionPlan,
    mode: InteractionMode,
    messages: JsonValue,
): ProcessingResult<ProtocolRequestPlan> {
    val rejected = requestRejection(request)
    if (rejected != null) {
        return rejected
    }
    return ProcessingResult.Success(completedPlan(request, plan, mode, messages))
}

/**
 * Returns the message array, or the failure that prevents one.
 *
 * The default mapping reads artifacts. An injected mapper does not, and its
 * value must already be a non-empty JSON array.
 */
private fun resolveMessages(
    request: ModelRequest,
    messageRequestMapper: MessageRequestMapper?,
): ProcessingResult<JsonValue> =
    when (val mapped = rawMessages(request, messageRequestMapper)) {
        is ProcessingResult.Failure -> mapped
        is ProcessingResult.Success -> acceptedMessages(mapped.value)
    }

/**
 * Returns the mapper value, or the default message array.
 */
private fun rawMessages(
    request: ModelRequest,
    messageRequestMapper: MessageRequestMapper?,
): ProcessingResult<JsonValue> {
    if (messageRequestMapper == null) {
        return mapOpenAiChatMessages(request.task.messages, request.task.artifacts)
    }
    // The mapper replaces the list only. Its type id is not the request type.
    val value = messageRequestMapper.mapMessages(request.task.messages).value
    return if (value is JsonValue) {
        ProcessingResult.Success(value)
    } else {
        requestFailure(
            ModelInteractionErrorCodes.INVALID_MESSAGE_DOCUMENT,
            "Message mapper must return a JSON value.",
        )
    }
}

/**
 * Returns [value] when it is a non-empty message array.
 */
private fun acceptedMessages(value: JsonValue): ProcessingResult<JsonValue> {
    val array = value as? JsonValue.ArrayValue
    if (array != null && array.values.isNotEmpty()) {
        return ProcessingResult.Success(array)
    }
    val empty = array != null
    val code =
        if (empty) {
            ModelInteractionErrorCodes.EMPTY_PROTOCOL_MESSAGES
        } else {
            ModelInteractionErrorCodes.INVALID_MESSAGE_DOCUMENT
        }
    val message =
        if (empty) {
            "Chat completions requires at least one message."
        } else {
            "Message mapper must return a JSON array."
        }
    return requestFailure(code, message)
}

/**
 * Returns a tool or generation failure, or null when both can be written.
 */
private fun requestRejection(request: ModelRequest): ProcessingResult.Failure? {
    val duplicate = duplicateToolDeclaration(request.task.tools)
    val nodes = request.task.parameters?.let { listOf(it) } ?: emptyList()
    val parameterFailure = validateGenerationParameters(nodes) as? ProcessingResult.Failure
    if (duplicate != null) {
        return ProcessingResult.Failure(duplicate)
    }
    return parameterFailure
}

/**
 * Returns the payload paired with the supplied [plan] instance.
 */
private fun completedPlan(
    request: ModelRequest,
    plan: ProtocolExecutionPlan,
    mode: InteractionMode,
    messages: JsonValue,
): ProtocolRequestPlan {
    val nodes = request.task.parameters?.let { listOf(it) } ?: emptyList()
    val parameters =
        when (val checked = validateGenerationParameters(nodes)) {
            is ProcessingResult.Success -> checked.value
            is ProcessingResult.Failure -> null
        }
    val tools = if (request.task.tools.isEmpty()) null else toolsJson(request.task.tools)
    return ProtocolRequestPlan(
        payload =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of(CHAT_REQUEST_TYPE),
                value = requestBody(request.target.modelName, messages, tools, parameters, mode),
            ),
        executionPlan = plan,
    )
}

/**
 * Returns the body in profile order.
 *
 * Omitted generation fields and an empty tool list stay absent. `stream` is
 * present for both modes.
 */
private fun requestBody(
    modelName: String,
    messages: JsonValue,
    tools: JsonValue?,
    parameters: GenerationParameters?,
    mode: InteractionMode,
): JsonValue {
    val members = ArrayList<Pair<String, JsonValue>>()
    members.add(MODEL to JsonValue.StringValue(modelName))
    members.add(MESSAGES to messages)
    if (tools != null) {
        members.add(TOOLS to tools)
    }
    parameters?.temperature?.let { temperature ->
        members.add(TEMPERATURE to JsonValue.NumberValue.of(temperature))
    }
    parameters?.topP?.let { topP ->
        members.add(TOP_P to JsonValue.NumberValue.of(topP))
    }
    parameters?.maxOutputTokens?.let { maxOutputTokens ->
        members.add(MAX_TOKENS to JsonValue.NumberValue.of(maxOutputTokens))
    }
    parameters?.stop?.let { stop ->
        members.add(STOP to JsonValue.ArrayValue.of(stop.map { JsonValue.StringValue(it) }))
    }
    parameters?.seed?.let { seed ->
        members.add(SEED to JsonValue.NumberValue.of(seed))
    }
    members.add(STREAM to JsonValue.BooleanValue(mode == InteractionMode.serverStream))
    return JsonValue.ObjectValue.of(members)
}

/**
 * Returns function tools in declaration order.
 *
 * A null description is omitted. The schema object is copied by reference into
 * the function member and is not interpreted.
 */
private fun toolsJson(tools: List<ToolDeclaration>): JsonValue {
    val values =
        tools.map { tool ->
            val functionMembers = ArrayList<Pair<String, JsonValue>>()
            functionMembers.add(NAME to JsonValue.StringValue(tool.name.value))
            tool.description?.let { description ->
                functionMembers.add(DESCRIPTION to JsonValue.StringValue(description))
            }
            functionMembers.add(PARAMETERS to tool.parameters)
            JsonValue.ObjectValue.of(
                listOf(
                    TYPE to JsonValue.StringValue(FUNCTION_TYPE),
                    FUNCTION to JsonValue.ObjectValue.of(functionMembers),
                ),
            )
        }
    return JsonValue.ArrayValue.of(values)
}

/**
 * Returns one adaptation failure that does not quote the request body.
 */
private fun requestFailure(
    code: String,
    message: String,
): ProcessingResult.Failure =
    ProcessingResult.Failure(
        ModelInteractionError(
            code = code,
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.of(ADAPTATION_PHASE),
            message = message,
        ),
    )

/** Unencoded chat request port. */
private const val CHAT_REQUEST_TYPE: String = "protocol.openai.chat-request"

/** Stage that records a request the protocol cannot build. */
private const val ADAPTATION_PHASE: String = "protocol_adaptation"

private const val MODEL: String = "model"
private const val MESSAGES: String = "messages"
private const val TOOLS: String = "tools"
private const val TEMPERATURE: String = "temperature"
private const val TOP_P: String = "top_p"
private const val MAX_TOKENS: String = "max_tokens"
private const val STOP: String = "stop"
private const val SEED: String = "seed"
private const val STREAM: String = "stream"
private const val TYPE: String = "type"
private const val FUNCTION: String = "function"
private const val FUNCTION_TYPE: String = "function"
private const val NAME: String = "name"
private const val DESCRIPTION: String = "description"
private const val PARAMETERS: String = "parameters"

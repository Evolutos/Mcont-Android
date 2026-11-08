// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ToolCall

/**
 * Returns the function calls on [message].
 *
 * A missing list and JSON null both mean this choice requested nothing. A
 * present value that is not an array of function calls fails the parse. The
 * argument text is kept exactly. This function does not execute a call.
 */
internal fun readOpenAiChatToolCalls(message: JsonValue.ObjectValue): ProcessingResult<List<ToolCall>> {
    val value = message[TOOL_CALLS]
    if (value == null || value == JsonValue.Null) {
        return ProcessingResult.Success(emptyList())
    }
    val listed = value as? JsonValue.ArrayValue
    if (listed == null) {
        return toolCallFailure("Chat completion tool calls must be an array.")
    }
    val calls = ArrayList<ToolCall>(listed.values.size)
    for (element in listed.values) {
        when (val call = oneToolCall(element)) {
            is ProcessingResult.Failure -> return call
            is ProcessingResult.Success -> calls.add(call.value)
        }
    }
    return ProcessingResult.Success(calls)
}

/**
 * Returns one function call.
 *
 * The id and name must be open identifiers. The type must be `function`.
 */
private fun oneToolCall(value: JsonValue): ProcessingResult<ToolCall> {
    val call = value as? JsonValue.ObjectValue
    val id = identifier((call?.get(ID) as? JsonValue.StringValue)?.value)
    val type = (call?.get(TYPE) as? JsonValue.StringValue)?.value
    val function = call?.get(FUNCTION) as? JsonValue.ObjectValue
    val name = identifier((function?.get(NAME) as? JsonValue.StringValue)?.value)
    val arguments = (function?.get(ARGUMENTS) as? JsonValue.StringValue)?.value
    if (call == null || id == null || type != FUNCTION_TYPE) {
        return toolCallFailure("Chat completion tool call must name a function and its arguments.")
    }
    if (name == null || arguments == null) {
        return toolCallFailure("Chat completion tool call must name a function and its arguments.")
    }
    return ProcessingResult.Success(ToolCall(id, name, arguments))
}

/**
 * Returns an open identifier for [value], or null when [value] is absent or illegal.
 */
private fun identifier(value: String?): OpenIdentifier? {
    if (value == null) {
        return null
    }
    // The service text is untrusted. parse rejects it without copying it into an error.
    return OpenIdentifier.parse(value)
}

/**
 * Returns one tool-call parse failure.
 *
 * [message] names the rule and does not include the call body.
 */
private fun toolCallFailure(message: String): ProcessingResult.Failure =
    ProcessingResult.Failure(
        ModelInteractionError(
            code = ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            category = ErrorCategory.protocol,
            phase = InteractionPhase.responseParsing,
            message = message,
        ),
    )

private const val TOOL_CALLS: String = "tool_calls"
private const val ID: String = "id"
private const val TYPE: String = "type"
private const val FUNCTION: String = "function"
private const val FUNCTION_TYPE: String = "function"
private const val NAME: String = "name"
private const val ARGUMENTS: String = "arguments"

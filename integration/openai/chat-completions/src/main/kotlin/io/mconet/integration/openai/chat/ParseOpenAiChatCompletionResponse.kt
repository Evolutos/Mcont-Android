// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.AssistantToolTurn
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ToolCall
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.TransportResponseMetadata

/**
 * Returns the text, shared finish reason, and usage from one success body.
 *
 * [payload] must use `protocol.openai.chat-response`, and [metadata] must be a
 * success outcome. Choice text is kept in service order and is not trimmed.
 * Finish reasons must be the same open identifier. A repeated choice index
 * fails. Image parts become artifacts in wire order. A choice with a
 * well-formed `tool_calls` list becomes one assistant tool turn. This function
 * does not build a model output.
 */
fun parseOpenAiChatCompletionResponse(
    payload: ErasedRuntimeValue,
    metadata: TransportResponseMetadata,
): ProcessingResult<ParsedTaskResponse> {
    if (metadata.outcome != TransportOutcome.success) {
        return parseFailure(
            ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME,
            "Chat completion success parsing requires a success transport outcome.",
        )
    }
    if (payload.typeId.value != CHAT_RESPONSE_TYPE) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_TYPE,
            "Payload is not a chat completion success value.",
        )
    }
    val body = payload.value as? JsonValue.ObjectValue
    if (body == null) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            "Chat completion success payload must be a JSON object.",
        )
    }
    return when (val choices = readChoices(body)) {
        is ProcessingResult.Failure -> choices
        is ProcessingResult.Success -> responseFor(choices.value, body["usage"], body)
    }
}

/**
 * Returns one parsed response when the choices share a legal finish reason.
 */
private fun responseFor(
    choices: List<ChoiceFacts>,
    usage: JsonValue?,
    body: JsonValue.ObjectValue,
): ProcessingResult<ParsedTaskResponse> {
    val reason = sharedReason(choices)
    if (reason is ProcessingResult.Failure) {
        return reason
    }
    val parsedUsage = usageValue(usage)
    if (parsedUsage is ProcessingResult.Failure) {
        return parsedUsage
    }
    val images = chatResponseArtifacts(body)
    if (images is ProcessingResult.Failure) {
        return images
    }
    val text = choices.joinToString(separator = "") { choice -> choice.text }
    val turns = ArrayList<AssistantToolTurn>()
    for (choice in choices) {
        // A choice with no calls stays in the joined text and is not a tool turn.
        if (choice.toolCalls.isNotEmpty()) {
            turns.add(AssistantToolTurn(choice.text, choice.toolCalls))
        }
    }
    return ProcessingResult.Success(
        ParsedTaskResponse(
            text = text,
            finishReason = (reason as ProcessingResult.Success).value,
            usage = (parsedUsage as ProcessingResult.Success).value,
            artifacts = (images as ProcessingResult.Success).value,
            assistantToolTurns = turns,
        ),
    )
}

/**
 * Returns every choice, rejecting an empty list or a repeated index.
 */
private fun readChoices(body: JsonValue.ObjectValue): ProcessingResult<List<ChoiceFacts>> {
    val choices = body[CHOICES] as? JsonValue.ArrayValue
    if (choices == null || choices.values.isEmpty()) {
        val code =
            if (choices == null) {
                ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD
            } else {
                EMPTY_CHOICES
            }
        val message =
            if (choices == null) {
                "Chat completion success payload must contain choices."
            } else {
                "OpenAI-compatible response choices must contain at least one choice."
            }
        return parseFailure(code, message)
    }
    return choiceFacts(choices.values)
}

/**
 * Returns the facts for [choices] in array order.
 */
private fun choiceFacts(choices: List<JsonValue>): ProcessingResult<List<ChoiceFacts>> {
    val facts = ArrayList<ChoiceFacts>(choices.size)
    val seen = HashSet<Long>()
    for (choice in choices) {
        when (val one = readChoice(choice)) {
            is ProcessingResult.Failure -> return one
            is ProcessingResult.Success -> {
                if (!seen.add(one.value.index)) {
                    return parseFailure(
                        ModelInteractionErrorCodes.DUPLICATE_CHOICE_INDEX,
                        "OpenAI-compatible response choice index is duplicated.",
                    )
                }
                facts.add(one.value)
            }
        }
    }
    return ProcessingResult.Success(facts)
}

/**
 * Returns one choice's index, text, and finish reason.
 */
private fun readChoice(value: JsonValue): ProcessingResult<ChoiceFacts> {
    val choice = value as? JsonValue.ObjectValue
    val parsedIndex = (choice?.get(INDEX) as? JsonValue.NumberValue)?.canonical?.toLongOrNull()
    val index = if (parsedIndex != null && parsedIndex >= 0 && parsedIndex <= MAX_SAFE_INTEGER) parsedIndex else null
    val message = choice?.get(MESSAGE) as? JsonValue.ObjectValue
    val reason = (choice?.get(FINISH_REASON) as? JsonValue.StringValue)?.value
    val incomplete = choice == null || message == null || reason == null
    if (incomplete || index == null) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            "Chat completion choice must contain an index, message, and finish reason.",
        )
    }
    val text = choiceText(message)
    if (text is ProcessingResult.Failure) {
        return text
    }
    return when (val calls = readOpenAiChatToolCalls(message)) {
        is ProcessingResult.Failure -> calls
        is ProcessingResult.Success ->
            ProcessingResult.Success(ChoiceFacts(index, (text as ProcessingResult.Success).value, reason, calls.value))
    }
}

/**
 * Returns message text.
 *
 * A string is kept exactly. Parts contribute their text in order. An image part
 * contributes no text. Null content is an empty tool-call body.
 */
private fun choiceText(message: JsonValue.ObjectValue): ProcessingResult<String> {
    val content = message[CONTENT]
    val text =
        when (content) {
            is JsonValue.StringValue -> content.value
            is JsonValue.ArrayValue -> partText(content)
            JsonValue.Null -> if (message[TOOL_CALLS] != null) "" else null
            else -> null
        }
    if (text == null) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            "Chat completion message content must be text.",
        )
    }
    return ProcessingResult.Success(text)
}

/**
 * Returns the concatenated text parts, or null when a part is not text or an image URL.
 */
private fun partText(parts: JsonValue.ArrayValue): String? {
    val text = StringBuilder()
    for (part in parts.values) {
        val objectPart = part as? JsonValue.ObjectValue ?: return null
        val type = (objectPart[TYPE] as? JsonValue.StringValue)?.value
        if (type == TEXT_PART) {
            val value = (objectPart[TEXT] as? JsonValue.StringValue)?.value ?: return null
            text.append(value)
        } else if (type != IMAGE_URL_PART) {
            return null
        }
    }
    return text.toString()
}

/**
 * Returns the shared finish reason, or a failure when the choices disagree or it is illegal.
 */
private fun sharedReason(choices: List<ChoiceFacts>): ProcessingResult<OpenIdentifier> {
    val first = choices.first().reason
    val same = choices.all { choice -> choice.reason == first }
    if (!same) {
        return parseFailure(
            ModelInteractionErrorCodes.AMBIGUOUS_FINISH_REASON,
            "Chat completion choices report different finish reasons.",
        )
    }
    val identifier = OpenIdentifier.parse(first)
    if (identifier == null) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_FINISH_REASON,
            "Finish reason must be an open identifier.",
        )
    }
    return ProcessingResult.Success(identifier)
}

/**
 * Returns reported usage, or null when the member is absent.
 */
private fun usageValue(usage: JsonValue?): ProcessingResult<ModelOutput.Usage?> {
    if (usage == null) {
        return ProcessingResult.Success(null)
    }
    val objectUsage = usage as? JsonValue.ObjectValue
    if (objectUsage == null) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            "Chat completion usage must be a JSON object.",
        )
    }
    val input = finiteCount(objectUsage[PROMPT_TOKENS])
    val output = finiteCount(objectUsage[COMPLETION_TOKENS])
    val total = finiteCount(objectUsage[TOTAL_TOKENS])
    val invalidCount = input?.isNaN() == true || output?.isNaN() == true
    if (invalidCount || total?.isNaN() == true) {
        return parseFailure(
            ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
            "Chat completion usage counts must be finite numbers.",
        )
    }
    return ProcessingResult.Success(
        ModelOutput.Usage(
            inputTokens = input,
            outputTokens = output,
            totalTokens = total,
        ),
    )
}

/**
 * Returns a finite count, null when [value] is absent, or [INVALID_COUNT] when it is not a finite number.
 */
private fun finiteCount(value: JsonValue?): Double? {
    if (value == null) {
        return null
    }
    val number = value as? JsonValue.NumberValue ?: return Double.NaN
    val count = number.canonical.toDouble()
    if (!count.isFinite()) {
        return Double.NaN
    }
    return count
}

/**
 * Returns one response-parsing failure.
 *
 * The message names the rule and does not include the body or a finish reason.
 */
private fun parseFailure(
    code: String,
    message: String,
): ProcessingResult.Failure =
    ProcessingResult.Failure(
        ModelInteractionError(
            code = code,
            category = ErrorCategory.protocol,
            phase = InteractionPhase.responseParsing,
            message = message,
        ),
    )

/**
 * Index, text, and finish reason of one choice.
 */
private class ChoiceFacts(
    val index: Long,
    val text: String,
    val reason: String,
    val toolCalls: List<ToolCall>,
)

/** Success body that contains no choice. */
private const val EMPTY_CHOICES: String = "empty_choices"

/** Decoded chat success port. */
private const val CHAT_RESPONSE_TYPE: String = "protocol.openai.chat-response"

/** Largest choice index that remains a safe integer. */
private const val MAX_SAFE_INTEGER: Long = 9007199254740991L

private const val CHOICES: String = "choices"
private const val INDEX: String = "index"
private const val MESSAGE: String = "message"
private const val FINISH_REASON: String = "finish_reason"
private const val CONTENT: String = "content"
private const val TYPE: String = "type"
private const val TEXT: String = "text"
private const val TEXT_PART: String = "text"
private const val IMAGE_URL_PART: String = "image_url"
private const val TOOL_CALLS: String = "tool_calls"
private const val PROMPT_TOKENS: String = "prompt_tokens"
private const val COMPLETION_TOKENS: String = "completion_tokens"
private const val TOTAL_TOKENS: String = "total_tokens"

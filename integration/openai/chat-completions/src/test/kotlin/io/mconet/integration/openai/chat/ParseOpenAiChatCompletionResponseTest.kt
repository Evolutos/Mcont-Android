// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.TransportResponseMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ParseOpenAiChatCompletionResponseTest {
    @Test
    fun readsSharedTextReasonAndUsage() {
        val parsed =
            assertIs<ProcessingResult.Success<ParsedTaskResponse>>(
                parseOpenAiChatCompletionResponse(payload(responseBody("stop", "stop")), successMetadata()),
            )
        assertEquals("hello", parsed.value.text)
        assertEquals(OpenIdentifier.of("stop"), parsed.value.finishReason)
        assertEquals(1.0, parsed.value.usage?.inputTokens)
        assertEquals(2.0, parsed.value.usage?.outputTokens)
        assertEquals(3.0, parsed.value.usage?.totalTokens)
        assertEquals(emptyList(), parsed.value.artifacts)
    }

    @Test
    fun rejectsTheDocumentedChoiceFailures() {
        val wrongType =
            parseOpenAiChatCompletionResponse(
                ErasedRuntimeValue(OpenIdentifier.of("json.value"), responseBody("stop", "stop")),
                successMetadata(),
            )
        val ambiguous = parseOpenAiChatCompletionResponse(payload(responseBody("stop", "length")), successMetadata())
        val illegal = parseOpenAiChatCompletionResponse(payload(responseBody(" ", " ")), successMetadata())
        val duplicate = parseOpenAiChatCompletionResponse(payload(responseBody("stop", "stop", sameIndex = true)), successMetadata())
        assertEquals(ModelInteractionErrorCodes.INVALID_RESPONSE_TYPE, assertIs<ProcessingResult.Failure>(wrongType).error.code)
        assertEquals(ModelInteractionErrorCodes.AMBIGUOUS_FINISH_REASON, assertIs<ProcessingResult.Failure>(ambiguous).error.code)
        assertEquals(ModelInteractionErrorCodes.INVALID_FINISH_REASON, assertIs<ProcessingResult.Failure>(illegal).error.code)
        assertEquals(ModelInteractionErrorCodes.DUPLICATE_CHOICE_INDEX, assertIs<ProcessingResult.Failure>(duplicate).error.code)
        assertNull(assertIs<ProcessingResult.Failure>(illegal).error.cause)
    }
}

private fun payload(body: JsonValue): ErasedRuntimeValue = ErasedRuntimeValue(OpenIdentifier.of("protocol.openai.chat-response"), body)

private fun successMetadata(): TransportResponseMetadata = TransportResponseMetadata(outcome = TransportOutcome.success, statusCode = 200)

private fun responseBody(
    firstReason: String,
    secondReason: String,
    sameIndex: Boolean = false,
): JsonValue {
    val secondIndex = if (sameIndex) 0 else 1
    return JsonValue.ObjectValue.of(
        listOf(
            "choices" to
                JsonValue.ArrayValue.of(
                    listOf(
                        choice(0, "hel", firstReason),
                        choice(secondIndex, "lo", secondReason),
                    ),
                ),
            "usage" to
                JsonValue.ObjectValue.of(
                    listOf(
                        "prompt_tokens" to JsonValue.NumberValue.of(1),
                        "completion_tokens" to JsonValue.NumberValue.of(2),
                        "total_tokens" to JsonValue.NumberValue.of(3),
                    ),
                ),
        ),
    )
}

private fun choice(
    index: Int,
    text: String,
    reason: String,
): JsonValue =
    JsonValue.ObjectValue.of(
        listOf(
            "index" to JsonValue.NumberValue.of(index),
            "message" to
                JsonValue.ObjectValue.of(
                    listOf(
                        "role" to JsonValue.StringValue("assistant"),
                        "content" to JsonValue.StringValue(text),
                    ),
                ),
            "finish_reason" to JsonValue.StringValue(reason),
        ),
    )

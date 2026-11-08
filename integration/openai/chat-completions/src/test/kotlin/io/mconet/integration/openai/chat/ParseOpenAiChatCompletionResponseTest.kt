// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ImageArtifact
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

    @Test
    fun recoversImagesInWireOrder() {
        val parsed =
            assertIs<ProcessingResult.Success<ParsedTaskResponse>>(
                parseOpenAiChatCompletionResponse(payload(imageBody()), successMetadata()),
            )
        val inline = assertIs<ImageArtifact.Inline>(parsed.value.artifacts[0])
        val remote = assertIs<ImageArtifact.Uri>(parsed.value.artifacts[1])
        assertEquals("choice-0-image-1", inline.id.value)
        assertEquals("image/png", inline.mediaType)
        assertEquals(byteArrayOf(1, 2, 3).toList(), inline.bytes.toByteArray().toList())
        assertEquals("choice-0-image-2", remote.id.value)
        assertEquals("https://example.test/cat.png", remote.uri.value)
        assertEquals("see", parsed.value.text)
        val rejected =
            parseOpenAiChatCompletionResponse(
                payload(imageBody(url = "ftp://example.test/cat.png", data = "data:image/png;base64,AQID")),
                successMetadata(),
            )
        assertEquals(
            ModelInteractionErrorCodes.INVALID_IMAGE_CONTENT,
            assertIs<ProcessingResult.Failure>(rejected).error.code,
        )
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

private fun imageBody(
    url: String = "https://example.test/cat.png",
    data: String = "data:image/png;base64,AQID",
): JsonValue =
    JsonValue.ObjectValue.of(
        listOf(
            "choices" to
                JsonValue.ArrayValue.of(
                    listOf(
                        JsonValue.ObjectValue.of(
                            listOf(
                                "index" to JsonValue.NumberValue.of(0),
                                "message" to
                                    JsonValue.ObjectValue.of(
                                        listOf(
                                            "role" to JsonValue.StringValue("assistant"),
                                            "content" to
                                                JsonValue.ArrayValue.of(
                                                    listOf(
                                                        JsonValue.ObjectValue.of(
                                                            listOf(
                                                                "type" to JsonValue.StringValue("text"),
                                                                "text" to JsonValue.StringValue("see"),
                                                            ),
                                                        ),
                                                        imagePart(data),
                                                        imagePart(url),
                                                    ),
                                                ),
                                        ),
                                    ),
                                "finish_reason" to JsonValue.StringValue("stop"),
                            ),
                        ),
                    ),
                ),
        ),
    )

private fun imagePart(url: String): JsonValue =
    JsonValue.ObjectValue.of(
        listOf(
            "type" to JsonValue.StringValue("image_url"),
            "image_url" to
                JsonValue.ObjectValue.of(
                    listOf("url" to JsonValue.StringValue(url)),
                ),
        ),
    )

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

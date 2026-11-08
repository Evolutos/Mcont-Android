// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.MessageRequestMapper
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

class BuildOpenAiChatCompletionRequestTest {
    @Test
    fun buildsJsonAndKeepsTheSamePlan() {
        val bytes = byteArrayOf(1, 2, 3)
        val image =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.inline"),
                bytes = ImmutableBytes.copyOf(bytes),
                mediaType = "image/png",
            )
        val plan = samplePlan()
        val built =
            assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(
                buildOpenAiChatCompletionRequest(
                    request = sampleRequest(image),
                    plan = plan,
                    mode = InteractionMode.unary,
                ),
            )
        val body = assertIs<JsonValue.ObjectValue>(built.value.payload.value)
        val messages = assertIs<JsonValue.ArrayValue>(body["messages"])
        val content = assertIs<JsonValue.ArrayValue>(assertIs<JsonValue.ObjectValue>(messages.values.single())["content"])
        val imageUrl = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ObjectValue>(content.values[1])["image_url"])
        assertEquals(JsonValue.StringValue("gpt-test"), body["model"])
        assertEquals(
            JsonValue.StringValue("data:image/png;base64,${Base64.getEncoder().encodeToString(bytes)}"),
            imageUrl["url"],
        )
        assertEquals(JsonValue.BooleanValue(false), body["stream"])
        assertEquals("protocol.openai.chat-request", built.value.payload.typeId.value)
        assertSame(plan, built.value.executionPlan)
    }

    @Test
    fun replacesOnlyTheMessageList() {
        val plan = samplePlan()
        val mapper =
            MessageRequestMapper {
                ErasedRuntimeValue(
                    typeId = OpenIdentifier.of("custom.messages"),
                    value =
                        JsonValue.ArrayValue.of(
                            listOf(
                                JsonValue.ObjectValue.of(
                                    listOf(
                                        "role" to JsonValue.StringValue("user"),
                                        "content" to JsonValue.StringValue("mapped"),
                                    ),
                                ),
                            ),
                        ),
                )
            }
        val built =
            assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(
                buildOpenAiChatCompletionRequest(
                    request = sampleRequest(image = null),
                    plan = plan,
                    mode = InteractionMode.serverStream,
                    messageRequestMapper = mapper,
                ),
            )
        val body = assertIs<JsonValue.ObjectValue>(built.value.payload.value)
        val message = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(body["messages"]).values.single())
        assertEquals(JsonValue.StringValue("mapped"), message["content"])
        assertEquals(JsonValue.BooleanValue(true), body["stream"])
        assertNull(body["tools"])
        assertSame(plan, built.value.executionPlan)
    }
}

private fun samplePlan(): ProtocolExecutionPlan =
    ProtocolExecutionPlan(
        method = "POST",
        path = "/chat/completions",
        primaryMediaType = "application/json",
        structuredSuffix = "json",
        requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
        successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
        errorTypeId = OpenIdentifier.of("protocol.openai.chat-error"),
        capabilities = emptySet(),
        bodySigningMode = "none",
    )

private fun sampleRequest(image: ImageArtifact?): ModelRequest {
    val message =
        TextMessage(
            role = OpenIdentifier.of("message.user"),
            text = " hello ",
            artifactId = image?.id,
        )
    return ModelRequest(
        target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.example"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-test",
            ),
        task =
            ConversationTask(
                descriptor = TaskDescriptor(type = OpenIdentifier.of("conversation.generate")),
                messages = listOf(message),
                artifacts = listOfNotNull(image),
            ),
    )
}

// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.integration.openai.chat.buildOpenAiChatCompletionRequest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Checks that a text call uses the conversation request and returns the client output.
 */
class InteractWithTextTest {
    /**
     * Forwards the conversation request and the caller's options.
     */
    @Test
    fun sendsTheSameProtocolJsonAsConversationRequest() {
        val input = input()
        val options = InteractionOptions(mode = InteractionMode.unary)
        val output = output(input.target)
        var seenRequest: ModelRequest? = null
        var seenOptions: InteractionOptions? = null
        val client =
            object : ModelClient {
                override suspend fun interact(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): ModelOutput {
                    // The double records the one call. It does not encode or send.
                    seenRequest = request
                    seenOptions = options
                    return output
                }

                override fun stream(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): TextStreamInteraction {
                    // A unary text call does not open a stream.
                    error("stream was not part of this call")
                }

                override suspend fun close() {
                    // The entry does not close the client.
                    error("close was not part of this call")
                }
            }
        val returned = runBlocking { interactWithText(client, input, options) }
        val sent = requireNotNull(seenRequest)

        // The body is the chat JSON of conversationRequest, and the output is the client's.
        assertSame(options, seenOptions)
        assertSame(output, returned)
        assertEquals(protocolBody(conversationRequest(input)), protocolBody(sent))
    }

    /**
     * Returns the chat JSON body for [request].
     */
    private fun protocolBody(request: ModelRequest): JsonValue.ObjectValue {
        val built =
            buildOpenAiChatCompletionRequest(
                request = request,
                plan = plan(),
                mode = InteractionMode.unary,
            )
        val success = assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(built)

        // The comparison is the unencoded body, not a second mapping.
        return assertIs<JsonValue.ObjectValue>(success.value.payload.value)
    }

    /**
     * Returns a chat plan that does not change the body.
     */
    private fun plan(): ProtocolExecutionPlan {
        // The ports match the chat request builder. This test does not send.
        return ProtocolExecutionPlan(
            method = "POST",
            path = "/chat/completions",
            primaryMediaType = "application/json",
            structuredSuffix = "json",
            requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
            successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
            errorTypeId = OpenIdentifier.of("json.value"),
            capabilities = emptySet(),
            bodySigningMode = "none",
        )
    }

    /**
     * Returns a user turn and one tool declaration.
     */
    private fun input(): ConversationRequestInput {
        val schema = JsonValue.ObjectValue.of(listOf("type" to JsonValue.StringValue("object")))

        // The tool is present so the shared JSON includes the declaration.
        return ConversationRequestInput(
            target = target(),
            messages = listOf(ConversationMessage(role = "user", text = "  hi  ")),
            tools = listOf(ConversationTool(OpenIdentifier.of("tool.lookup"), schema, "  ")),
        )
    }

    /**
     * Returns the target used by this test.
     */
    private fun target(): ModelTarget {
        // The model name is what the chat body copies into `model`.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }

    /**
     * Returns the output the client double hands back.
     */
    private fun output(target: ModelTarget): ModelOutput {
        // The text is fixed so the assertion can use identity.
        return ModelOutput(target, OutputStatus.completed, "done")
    }
}

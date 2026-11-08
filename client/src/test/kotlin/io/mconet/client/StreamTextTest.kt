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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Checks that a text stream uses the conversation request and returns the client stream.
 */
class StreamTextTest {
    /**
     * Forwards the conversation request and the caller's options without starting a read.
     */
    @Test
    fun returnsTheSameProtocolJsonAsConversationRequest() {
        val input = input()
        val options = InteractionOptions(mode = InteractionMode.serverStream)
        val interaction = interaction(input.target)
        var seenRequest: ModelRequest? = null
        var seenOptions: InteractionOptions? = null
        val client =
            object : ModelClient {
                override suspend fun interact(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): ModelOutput {
                    // A stream entry does not make a unary call.
                    error("interact was not part of this call")
                }

                override fun stream(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): TextStreamInteraction {
                    // The double records the call. It does not read a response.
                    seenRequest = request
                    seenOptions = options
                    return interaction
                }

                override suspend fun close() {
                    // The entry does not close the client.
                    error("close was not part of this call")
                }
            }
        val returned = streamText(client, input, options)
        val sent = requireNotNull(seenRequest)

        // The body is the chat JSON of conversationRequest. The stream object is unchanged.
        assertSame(options, seenOptions)
        assertSame(interaction, returned)
        assertEquals(protocolBody(conversationRequest(input)), protocolBody(sent))
    }

    /**
     * Returns the chat JSON body for [request] in server-stream mode.
     */
    private fun protocolBody(request: ModelRequest): JsonValue.ObjectValue {
        val built =
            buildOpenAiChatCompletionRequest(
                request = request,
                plan = plan(),
                mode = InteractionMode.serverStream,
            )
        val success = assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(built)

        // The comparison is the unencoded body, including stream set to true.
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
     * Returns a stream that has not been collected.
     */
    private fun interaction(target: ModelTarget): TextStreamInteraction {
        val output = ModelOutput(target, OutputStatus.completed, "done")

        // Empty events show that this test never starts the read.
        return object : TextStreamInteraction {
            override val events: Flow<TextStreamEvent> = emptyFlow()

            override suspend fun output(): ModelOutput = output
        }
    }
}

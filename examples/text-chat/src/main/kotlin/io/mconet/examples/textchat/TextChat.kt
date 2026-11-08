// Copyright © 2026 Mcont.

package io.mconet.examples.textchat

import io.mconet.client.ConversationMessage
import io.mconet.client.ConversationRequestInput
import io.mconet.client.ExecutableConversationTool
import io.mconet.client.ModelClient
import io.mconet.client.TextStreamEvent
import io.mconet.client.TextStreamInteraction
import io.mconet.client.conversationRequest
import io.mconet.client.interactWithText
import io.mconet.client.interactWithTools
import io.mconet.client.streamText
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.spi.InteractionOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking

/**
 * Builds one conversation and runs it through the public client entries.
 *
 * The client in this sample stores no transport and reads no credential.
 * An application replaces [InMemoryChat] with the client it opened.
 */
fun main() {
    val input = textChatInput()
    val request = conversationRequest(input)
    val output = runBlocking { runTextChat(InMemoryChat(), input) }

    // The task family and the finished text are the whole visible result.
    println(request.task.descriptor.type.value)
    println(output.text)
}

/**
 * Returns the text, stream, and tool results for [input].
 *
 * The tool list is the function passed here. Tools stored on [input] are not read.
 */
private suspend fun runTextChat(
    client: ModelClient,
    input: ConversationRequestInput,
): ModelOutput {
    val unary = interactWithText(client, input)
    val streamed = streamText(client, input).output()
    val withTools = interactWithTools(client, input, listOf(lookupTool()))

    // The three entries describe the same conversation. This sample keeps the tool result.
    check(unary.text == streamed.text)
    return withTools
}

/**
 * Returns a short system turn and a user turn.
 */
private fun textChatInput(): ConversationRequestInput {
    // No service access is stored. Opening a connection is the caller's client.
    return ConversationRequestInput(
        target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "m",
            ),
        messages =
            listOf(
                ConversationMessage(role = "system", text = "Answer briefly."),
                ConversationMessage(role = "user", text = "Hello"),
            ),
    )
}

/**
 * Returns a lookup function whose result is the argument text.
 */
private fun lookupTool(): ExecutableConversationTool {
    val schema = JsonValue.ObjectValue.of(listOf("type" to JsonValue.StringValue("object")))

    // The argument text is not parsed. This sample does not call a remote tool.
    return ExecutableConversationTool(
        name = OpenIdentifier.of("tool.lookup"),
        parameters = schema,
        description = "Look up a fact.",
    ) { arguments ->
        arguments
    }
}

/**
 * Client that answers from memory.
 *
 * [interact] and [stream] do not send. [close] has no engine to release.
 */
private class InMemoryChat : ModelClient {
    private var closed = false

    override suspend fun interact(
        request: ModelRequest,
        options: InteractionOptions,
    ): ModelOutput {
        // A closed client does not answer. The request is not encoded.
        check(!closed)
        return finished(request.target)
    }

    override fun stream(
        request: ModelRequest,
        options: InteractionOptions,
    ): TextStreamInteraction {
        // The stream is already finished. Collecting it does not open a socket.
        return FinishedStream(finished(request.target))
    }

    override suspend fun close() {
        // A second close stays closed. There is no engine to release.
        closed = true
    }
}

/**
 * Stream whose text was assembled before the caller collects it.
 */
private class FinishedStream(
    private val assembled: ModelOutput,
) : TextStreamInteraction {
    override val events: Flow<TextStreamEvent> = emptyFlow()

    override suspend fun output(): ModelOutput {
        // The assembled output is the same object the unary call returns.
        return assembled
    }
}

/**
 * Returns a completed answer for [target].
 */
private fun finished(target: ModelTarget): ModelOutput {
    // No tool turn is attached, so the tool loop returns this answer.
    return ModelOutput(target, OutputStatus.completed, "done")
}

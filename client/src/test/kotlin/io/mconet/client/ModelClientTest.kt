// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.spi.InteractionOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Checks that a client can stream and close in addition to interact.
 */
class ModelClientTest {
    /**
     * Returns the stream for the request and records one close.
     */
    @Test
    fun exposesStreamAndClose() {
        val request = request()
        val interaction = fixedStream()
        var closed = 0
        val client =
            object : ModelClient {
                override fun stream(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): TextStreamInteraction {
                    // The double does not start a read. It returns the prepared interaction.
                    return interaction
                }

                override suspend fun close() {
                    // Each close is counted. This double does not release an engine.
                    closed += 1
                }

                override suspend fun interact(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): ModelOutput = output(request)
            }
        val streamed = client.stream(request)
        runBlocking { client.close() }

        // stream is not a suspending call. close is available on the same client.
        assertSame(interaction, streamed)
        assertEquals(1, closed)
        assertEquals("ok", runBlocking { client.interact(request) }.text)
    }

    /**
     * Returns a request that satisfies the domain constructor.
     */
    private fun request(): ModelRequest {
        // The message is present only so the request can be built.
        return ModelRequest(
            target(),
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hi")),
            ),
        )
    }

    /**
     * Returns a stream with one fixed fragment.
     */
    private fun fixedStream(): TextStreamInteraction {
        // This interaction does not share an execution. It only fills the return type.
        return object : TextStreamInteraction {
            override val events: Flow<TextStreamEvent> = flowOf(TextStreamEvent("hi"))

            override suspend fun output(): ModelOutput = output(request())
        }
    }

    /**
     * Returns an output for [request].
     */
    private fun output(request: ModelRequest): ModelOutput {
        // The target is copied from the request so the output stays attached to it.
        return ModelOutput(request.target, OutputStatus.completed, "ok")
    }

    /**
     * Returns the target used by the test request.
     */
    private fun target(): ModelTarget {
        // The protocol id is a legal identifier. This test does not select an adapter.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }
}

// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.authorization.standard.NoAuthorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakePayloadEncoder
import io.mconet.testing.FakeTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Checks that a caller slot replaces one chat default and a null slot keeps it.
 */
class OpenAiCompatibleComponentOverrideTest {
    /**
     * Removes the three chat handlers when the caller passes an empty list.
     */
    @Test
    fun emptyHandlerListReplacesTheChatHandlers() {
        val transport = successTransport()
        val client = client(RuntimeComponents(transport = transport, authorizationHandlers = emptyList()))
        try {
            val thrown =
                assertFailsWith<ModelInteractionException> {
                    runBlocking { client.interact(chatRequest()) }
                }

            // The chat encoder and decoders stayed, so the failure is the empty handler list.
            assertEquals(ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND, thrown.error.code)
            assertEquals(0, transport.sendCalls().size)
        } finally {
            runBlocking { client.close() }
        }
    }

    /**
     * Uses the caller encoder instead of the chat encoder.
     */
    @Test
    fun nonNullEncoderReplacesTheChatEncoder() {
        val transport = successTransport()
        val encoder =
            FakePayloadEncoder(
                requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
            )
        val client =
            client(
                RuntimeComponents(
                    transport = transport,
                    payloadEncoder = encoder,
                ),
            )
        try {
            assertFailsWith<ModelInteractionException> {
                runBlocking { client.interact(chatRequest()) }
            }

            // The replacement encoded the chat payload. The chat encoder would have left this empty.
            assertEquals(listOf(OpenIdentifier.of("protocol.openai.chat-request")), encoder.typeIds())
            assertEquals(1, transport.sendCalls().size)
        } finally {
            runBlocking { client.close() }
        }
    }

    /**
     * Uses the caller reader instead of the chat reader.
     */
    @Test
    fun nonNullReaderReplacesTheChatReader() {
        val transport = openingTransport()
        val reads = AtomicInteger(0)
        val encoder =
            FakePayloadEncoder(
                requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
                capabilities = setOf(OpenIdentifier.of("server_stream")),
            )
        val client =
            client(
                RuntimeComponents(
                    transport = transport,
                    payloadEncoder = encoder,
                    serverStreamReader = countingReader(reads),
                ),
            )
        try {
            assertFailsWith<ModelInteractionException> {
                runBlocking { client.stream(chatRequest()).output() }
            }

            // The fake transport has no stream capability, so the replacement encoder supplies it.
            assertEquals(1, reads.get())
            assertEquals(1, transport.openCalls().size)
            assertEquals(0, transport.sendCalls().size)
        } finally {
            runBlocking { client.close() }
        }
    }

    /**
     * Returns a chat client whose [components] replace the matching defaults.
     */
    private fun client(components: RuntimeComponents): ModelClient {
        // The factory arguments remain the only target and service access.
        return openAiCompatibleClient(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "m",
            ),
            ServiceAccess(UriValue.parse("https://api.example/v1"), NoAuthorization),
            ModelClientConfiguration(components = components),
        )
    }

    /**
     * Returns a chat request that uses the client service access.
     */
    private fun chatRequest(): ModelRequest {
        // The task type is the one chat binding. The request does not carry its own access.
        return ModelRequest(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "m",
            ),
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
        )
    }

    /**
     * Returns a transport whose success body is empty JSON bytes.
     */
    private fun successTransport(): FakeTransport {
        // The content type matches the chat plan. The body is not a chat payload.
        val metadata =
            TransportResponseMetadata(
                outcome = TransportOutcome.success,
                statusCode = 200,
                headers = listOf(HeaderField.of("content-type", "application/json")),
            )
        return FakeTransport { _, _ -> TransportResponse(metadata, ImmutableBytes.EMPTY) }
    }

    /**
     * Returns a transport that opens an empty frame stream.
     */
    private fun openingTransport(): FakeTransport {
        // The reader is what the test observes. The frames are unused.
        val metadata =
            TransportResponseMetadata(
                outcome = TransportOutcome.success,
                statusCode = 200,
                headers = listOf(HeaderField.of("content-type", "application/json")),
            )
        return FakeTransport.opening(
            onSend = { _, _ -> TransportResponse(metadata, ImmutableBytes.EMPTY) },
            onOpen = { _, _ -> StreamingTransportResponse(metadata, emptyFlow()) },
        )
    }

    /**
     * Returns a reader that increments [reads] and returns an unusable payload.
     */
    private fun countingReader(reads: AtomicInteger): ServerStreamReader {
        // The type id is the chat success port. The value is not a chat object.
        return object : ServerStreamReader {
            override val descriptor: ComponentDescriptor =
                ComponentDescriptor(
                    name = "reader.override",
                    version = "0.1.0",
                    capabilities = emptySet(),
                    source = ComponentDescriptor.APPLICATION,
                )

            override suspend fun read(
                frames: Flow<ImmutableBytes>,
                maxBodyBytes: Long,
                maxFrameBytes: Long,
                onText: (String) -> Unit,
            ): ErasedRuntimeValue {
                reads.incrementAndGet()
                return ErasedRuntimeValue(OpenIdentifier.of("protocol.openai.chat-response"), "aggregate")
            }
        }
    }
}

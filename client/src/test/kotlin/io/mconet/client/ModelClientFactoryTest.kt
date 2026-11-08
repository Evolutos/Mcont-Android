// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakePayloadDecoder
import io.mconet.testing.FakePayloadEncoder
import io.mconet.testing.FakeTaskProtocolAdapter
import io.mconet.testing.FakeTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Checks that the plain client delegates calls and does not install chat parts.
 */
class ModelClientFactoryTest {
    /**
     * Uses unary by default and keeps the request target.
     */
    @Test
    fun interactUsesUnaryAndTheRequestTarget() {
        val transport = successTransport()
        val client = modelClient(configuration(transport, reader = null))
        val output = runBlocking { client.interact(request()) }

        // The client default target is a different service. The output keeps the request target.
        assertEquals(OutputStatus.completed, output.status)
        assertEquals("hello", output.text)
        assertEquals("service.vendor", output.target.serviceId.value)
        assertEquals(1, transport.sendCalls().size)
        assertEquals(0, transport.openCalls().size)
    }

    /**
     * Lets a call mode replace the entry default.
     */
    @Test
    fun callModeOverridesTheEntryDefault() {
        val transport = successTransport()
        val reader = textReader("piece")
        val client = modelClient(configuration(transport, reader))
        val streamed = runBlocking { client.interact(request(), InteractionOptions(mode = InteractionMode.serverStream)) }
        val forcedUnary = client.stream(request(), InteractionOptions(mode = InteractionMode.unary))
        val unaryOutput = runBlocking { forcedUnary.output() }

        // interact can stream, and stream can be forced back to one send.
        assertEquals("hello", streamed.text)
        assertEquals("hello", unaryOutput.text)
        assertEquals(1, transport.openCalls().size)
        assertEquals(1, transport.sendCalls().size)
    }

    /**
     * Starts one server stream and forwards reader text.
     */
    @Test
    fun streamForwardsReaderTextOnce() {
        val transport = successTransport()
        val client = modelClient(configuration(transport, textReader("piece")))
        val interaction = client.stream(request())
        assertEquals(0, transport.openCalls().size)
        val texts = runBlocking { interaction.events.map { event -> event.text }.toList() }
        val output = runBlocking { interaction.output() }

        // The stream object was returned before the read. Text and output share that one open.
        assertEquals(listOf("piece"), texts)
        assertEquals("hello", output.text)
        assertEquals(1, transport.openCalls().size)
        assertEquals(0, transport.sendCalls().size)
    }

    /**
     * Uses the client access when the request does not carry one.
     */
    @Test
    fun requestWithoutAccessUsesTheClientDefault() {
        val transport = successTransport()
        val access = ServiceAccess(UriValue.parse("https://client.example/v1"), TestAuthorization)
        val client = modelClient(configuration(transport, reader = null, serviceAccess = access))
        val bare =
            ModelRequest(
                ModelTarget(
                    serviceId = OpenIdentifier.of("service.vendor"),
                    protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                    modelName = "model-a",
                ),
                ConversationTask(
                    TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                    listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
                ),
            )
        val output = runBlocking { client.interact(bare) }

        // The factory passed the configuration through. The request target is still the call target.
        assertEquals("hello", output.text)
        assertEquals("service.vendor", output.target.serviceId.value)
        val sent = transport.sendCalls().single()
        val endpoint = sent.first.url
        assertTrue(endpoint.value.contains("client.example"))
    }

    /**
     * Forwards text from the call reader when the client also has one.
     */
    @Test
    fun callReaderReplacesTheClientReader() {
        val transport = successTransport()
        val client = modelClient(configuration(transport, textReader("client")))
        val interaction =
            client.stream(
                request(),
                InteractionOptions(components = RuntimeComponents(serverStreamReader = textReader("call"))),
            )
        val texts = runBlocking { interaction.events.map { event -> event.text }.toList() }

        // Options replace the client reader for this stream only.
        assertEquals(listOf("call"), texts)
        assertEquals(1, transport.openCalls().size)
    }

    /**
     * Does not send after close, and does not send when no reader is installed.
     */
    @Test
    fun closedClientAndMissingReaderDoNotSend() {
        val transport = successTransport()
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val client = modelClient(configuration(transport, reader = null, handlers = listOf(handler)))
        runBlocking { client.close() }
        val closedInteract =
            assertFailsWith<ModelInteractionException> {
                runBlocking { client.interact(request()) }
            }
        val closedStream = client.stream(request())
        val closedOutput =
            assertFailsWith<ModelInteractionException> {
                runBlocking { closedStream.output() }
            }
        val openClient = modelClient(configuration(successTransport(), reader = null))
        val missingReader =
            assertFailsWith<ModelInteractionException> {
                runBlocking { openClient.stream(request()).output() }
            }

        // Close and a missing reader both stop before the handler and the transport.
        assertEquals(ModelInteractionErrorCodes.CLIENT_CLOSED, closedInteract.error.code)
        assertEquals(ModelInteractionErrorCodes.CLIENT_CLOSED, closedOutput.error.code)
        assertEquals(ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER, missingReader.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, missingReader.error.category)
        assertEquals(InteractionPhase.resolution, missingReader.error.phase)
        assertEquals(0, transport.sendCalls().size)
        assertEquals(0, transport.openCalls().size)
        assertEquals(0, handler.applications().size)
        assertTrue(closedInteract.error.message.contains("closed"))
    }

    /**
     * Returns a client configuration whose slots match the test plan.
     */
    private fun configuration(
        transport: FakeTransport,
        reader: ServerStreamReader?,
        handlers: List<AuthorizationHandler>? = null,
        serviceAccess: ServiceAccess? = null,
    ): ModelClientConfiguration {
        // The default target must not replace the request target.
        return ModelClientConfiguration(
            defaultServiceAccess = serviceAccess,
            defaultTarget =
                ModelTarget(
                    serviceId = OpenIdentifier.of("service.client"),
                    protocolId = OpenIdentifier.of("protocol.client"),
                    modelName = "client-model",
                ),
            components =
                RuntimeComponents(
                    taskProtocolAdapter = adapter(),
                    payloadEncoder = FakePayloadEncoder(requestTypeId = OpenIdentifier.of("protocol.request")),
                    successPayloadDecoder =
                        FakePayloadDecoder(
                            OpenIdentifier.of("protocol.response"),
                            responseTypeId = OpenIdentifier.of("protocol.response"),
                        ),
                    errorPayloadDecoder =
                        FakePayloadDecoder(
                            OpenIdentifier.of("protocol.error"),
                            responseTypeId = OpenIdentifier.of("protocol.error"),
                        ),
                    transport = transport,
                    serverStreamReader = reader,
                    authorizationHandlers =
                        handlers ?: listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                ),
        )
    }

    /**
     * Returns an adapter that accepts the call and parses a completed reply.
     */
    private fun adapter(): FakeTaskProtocolAdapter {
        // The ports match the fake encoder and decoders. The plan does not sign.
        return FakeTaskProtocolAdapter(
            supported = true,
            plan =
                ProtocolExecutionPlan(
                    method = "POST",
                    path = "/v1/custom",
                    primaryMediaType = "application/custom",
                    structuredSuffix = null,
                    requestTypeId = OpenIdentifier.of("protocol.request"),
                    successTypeId = OpenIdentifier.of("protocol.response"),
                    errorTypeId = OpenIdentifier.of("protocol.error"),
                    capabilities = emptySet(),
                    bodySigningMode = "none",
                ),
            parsed = ParsedTaskResponse("hello", OpenIdentifier.of("stop")),
            failure =
                ModelInteractionError(
                    code = "invalid_response_payload",
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.decoding,
                    message = "The error payload was not usable.",
                ),
        )
    }

    /**
     * Returns a transport that succeeds for both send and open.
     */
    private fun successTransport(): FakeTransport {
        // The content type matches the plan so a unary success can be decoded.
        val metadata =
            TransportResponseMetadata(
                outcome = TransportOutcome.success,
                statusCode = 200,
                headers = listOf(HeaderField.of("content-type", "application/custom")),
            )
        return FakeTransport.opening(
            onSend = { _, _ -> TransportResponse(metadata, ImmutableBytes.EMPTY) },
            onOpen = { _, _ -> StreamingTransportResponse(metadata, emptyFlow()) },
        )
    }

    /**
     * Returns a reader that emits [text] and a payload the adapter accepts.
     */
    private fun textReader(text: String): ServerStreamReader {
        // The type id is not rewritten. The text is the only fragment.
        return object : ServerStreamReader {
            override val descriptor: ComponentDescriptor =
                ComponentDescriptor(
                    name = "reader.test",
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
                onText(text)
                return ErasedRuntimeValue(OpenIdentifier.of("protocol.response"), "aggregate")
            }
        }
    }

    /**
     * Returns a request whose target differs from the client default.
     */
    private fun request(): ModelRequest {
        // Authorization is present so the runtime can select the test handler.
        return ModelRequest(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            ),
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
            ServiceAccess(UriValue.parse("https://api.example/v1"), TestAuthorization),
        )
    }

    /**
     * Authorization matched by the test handler.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

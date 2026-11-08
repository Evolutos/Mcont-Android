// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeTransport
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Checks the server-stream branch after authorization.
 */
class ExecuteServerStreamTest {
    /**
     * Opens a streaming transport and keeps the reader type id.
     */
    @Test
    fun opensWithoutSendingOrUsingTheSuccessDecoder() {
        val frame = ImmutableBytes.copyOf("frame".encodeToByteArray())
        val success = unarySuccessDecoder()
        val reader = FrameRecordingReader(OpenIdentifier.of("protocol.stream.custom"))
        val adapter = unaryAdapter(ParsedTaskResponse("streamed", OpenIdentifier.of("stop")))
        val transport =
            FakeTransport.opening(
                onSend = { _, _ -> error("send") },
                onOpen = { _, _ ->
                    // The frames stay separate. The content type is not a success-decoder input.
                    StreamingTransportResponse(
                        metadata(TransportOutcome.success, "text/plain"),
                        flowOf(frame),
                    )
                },
            )
        val output = run(adapter, success, unaryErrorDecoder(), transport, reader)
        val opened = transport.openCalls().single()
        assertEquals("streamed", output.text)
        assertEquals(OutputStatus.completed, output.status)
        assertEquals(DEADLINE, opened.second.deadline)
        assertEquals(2048L, opened.second.maxResponseBodyBytes)
        assertEquals(listOf(frame), reader.frames)
        assertEquals(2048L, reader.maxBodyBytes)
        assertEquals(128L, reader.maxFrameBytes)
        assertEquals(OpenIdentifier.of("protocol.stream.custom"), adapter.responsePayloads.single().typeId)
        assertTrue(success.bodies.isEmpty())
        assertTrue(transport.sendCalls().isEmpty())
    }

    /**
     * Gives the reader one frame when the transport can only send.
     */
    @Test
    fun givesTheReaderOneFrameFromSend() {
        val body = ImmutableBytes.copyOf("whole".encodeToByteArray())
        val reader = FrameRecordingReader(OpenIdentifier.of("protocol.stream.custom"))
        val transport = unaryResponse(TransportOutcome.success, "text/plain", body)
        run(
            unaryAdapter(ParsedTaskResponse("once")),
            unarySuccessDecoder(),
            unaryErrorDecoder(),
            transport,
            reader,
        )
        assertEquals(listOf(body), reader.frames)
        assertTrue(transport.openCalls().isEmpty())
        assertEquals(1, transport.sendCalls().size)
    }

    /**
     * Parses a streaming service error with the error decoder.
     */
    @Test
    fun parsesAStreamingServiceError() {
        val body = ImmutableBytes.copyOf("err".encodeToByteArray())
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val failure = unaryServiceFailure()
        val adapter = unaryAdapter(ParsedTaskResponse("unused"), failure)
        val transport =
            FakeTransport.opening(
                onSend = { _, _ -> error("send") },
                onOpen = { _, _ ->
                    StreamingTransportResponse(metadata(TransportOutcome.serviceError, "text/html"), flowOf(body))
                },
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(adapter, success, error, transport, FrameRecordingReader(OpenIdentifier.of("protocol.stream.custom")))
            }
        assertSame(failure, thrown.error)
        assertEquals(listOf(body), error.bodies)
        assertTrue(success.bodies.isEmpty())
        assertTrue(adapter.responsePayloads.isEmpty())
    }

    /**
     * Stops a streaming error body past its ceiling before decoding.
     */
    @Test
    fun stopsAnErrorBodyPastItsCeiling() {
        val error = unaryErrorDecoder()
        val transport =
            FakeTransport.opening(
                onSend = { _, _ -> error("send") },
                onOpen = { _, _ ->
                    StreamingTransportResponse(
                        metadata(TransportOutcome.serviceError, "text/html"),
                        flowOf(ImmutableBytes.copyOf(byteArrayOf(1, 2, 3, 4, 5))),
                    )
                },
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    unaryAdapter(ParsedTaskResponse("unused")),
                    unarySuccessDecoder(),
                    error,
                    transport,
                    FrameRecordingReader(OpenIdentifier.of("protocol.stream.custom")),
                    maxStreamingErrorBodyBytes = 4L,
                )
            }
        assertEquals(ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE, thrown.error.code)
        assertEquals(ErrorCategory.invalidRequest, thrown.error.category)
        assertEquals(InteractionPhase.transport, thrown.error.phase)
        assertEquals("Response body exceeds its byte limit.", thrown.error.message)
        assertTrue(error.bodies.isEmpty())
    }

    /**
     * Hides an open failure and does not read.
     */
    @Test
    fun hidesAnOpenFailure() {
        val secret = "stream-secret"
        val reader = FrameRecordingReader(OpenIdentifier.of("protocol.stream.custom"))
        val transport =
            FakeTransport.opening(
                onSend = { _, _ -> error("send") },
                onOpen = { _, _ ->
                    // The message stands in for a detail that must not be stored.
                    throw IllegalStateException(secret)
                },
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    unaryAdapter(ParsedTaskResponse("unused")),
                    unarySuccessDecoder(),
                    unaryErrorDecoder(),
                    transport,
                    reader,
                )
            }
        assertEquals(ModelInteractionErrorCodes.TRANSPORT_FAILED, thrown.error.code)
        assertEquals(ErrorCategory.network, thrown.error.category)
        assertEquals(InteractionPhase.transport, thrown.error.phase)
        assertEquals("The transport did not return a response.", thrown.error.message)
        assertNull(thrown.error.cause)
        assertTrue(!thrown.error.message.contains(secret))
        assertTrue(reader.frames.isEmpty())
        assertTrue(transport.sendCalls().isEmpty())
    }

    /**
     * Runs one server stream.
     */
    private fun run(
        adapter: UnaryAdapter,
        success: RecordingDecoder,
        error: RecordingDecoder,
        transport: FakeTransport,
        reader: FrameRecordingReader,
        maxStreamingErrorBodyBytes: Long = 1024L,
    ): ModelOutput {
        // The handler is present so authorization can finish before the stream opens.
        return runBlocking {
            execute(
                request(),
                InteractionOptions(
                    deadline = DEADLINE,
                    maxResponseBodyBytes = 2048L,
                    maxStreamingErrorBodyBytes = maxStreamingErrorBodyBytes,
                    maxFrameBytes = 128L,
                    components =
                        RuntimeComponents(
                            taskProtocolAdapter = adapter,
                            successPayloadDecoder = success,
                            errorPayloadDecoder = error,
                            transport = transport,
                            authorizationHandlers = listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                            serverStreamReader = reader,
                        ),
                ),
                InteractionMode.serverStream,
                componentSources = suppliedComponents(),
            )
        }
    }

    /**
     * Returns a request whose authorization kind is api-key.
     */
    private fun request(): ModelRequest {
        // The target is the one a successful stream output must keep.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        return ModelRequest(
            target,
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

/**
 * Returns response metadata with one content type.
 */
private fun metadata(
    outcome: TransportOutcome,
    mediaType: String,
): TransportResponseMetadata {
    // The header is present so a success path can show that it is not checked.
    return TransportResponseMetadata(
        outcome,
        200,
        listOf(HeaderField.of("content-type", mediaType)),
    )
}

/** Deadline that is still in the future for this suite. */
private val DEADLINE: Instant = Instant.parse("2099-01-01T00:00:00Z")

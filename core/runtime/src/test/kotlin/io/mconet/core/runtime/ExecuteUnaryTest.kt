// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.AssistantToolTurn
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
import io.mconet.core.domain.ToolCall
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.TransportRequest
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeServerStreamReader
import io.mconet.testing.FakeTransport
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Checks unary send, the fixed decoders, and model-output assembly.
 */
class ExecuteUnaryTest {
    /**
     * Sends the authorized request and copies the parsed facts onto the request target.
     */
    @Test
    fun assemblesTheParsedResponse() {
        val body = ImmutableBytes.copyOf("success".encodeToByteArray())
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val turn =
            AssistantToolTurn(
                text = "hello",
                toolCalls =
                    listOf(
                        ToolCall(
                            id = OpenIdentifier.of("call.1"),
                            name = OpenIdentifier.of("tool.lookup"),
                            arguments = "{ }",
                        ),
                    ),
            )
        val parsed =
            ParsedTaskResponse(
                text = "hello",
                finishReason = OpenIdentifier.of("stop"),
                usage = ModelOutput.Usage(inputTokens = 1.0, outputTokens = 2.0, totalTokens = 3.0),
                assistantToolTurns = listOf(turn),
            )
        val adapter = unaryAdapter(parsed)
        val output =
            run(
                adapter,
                success,
                error,
                unaryResponse(TransportOutcome.success, "application/custom; charset=utf-8", body),
            )
        val sent = success.bodies.single()
        // The charset parameter still matches the plan. The error decoder is not used.
        assertEquals(OutputStatus.completed, output.status)
        assertEquals("hello", output.text)
        assertEquals(OpenIdentifier.of("stop"), output.finishReason)
        assertEquals(parsed.usage, output.usage)
        assertEquals(parsed.assistantToolTurns, output.assistantToolTurns)
        assertEquals(OpenIdentifier.of("service.vendor"), output.target.serviceId)
        assertEquals(listOf(body), success.bodies)
        assertTrue(error.bodies.isEmpty())
        assertEquals(OpenIdentifier.of("protocol.response"), adapter.responsePayloads.single().typeId)
        assertSame(sent, adapter.responsePayloads.single().value)
        assertTrue(adapter.errorPayloads.isEmpty())
    }

    /**
     * Uses an unknown status when the service reports no finish reason.
     */
    @Test
    fun usesUnknownStatusWithoutAFinishReason() {
        val output =
            run(
                unaryAdapter(ParsedTaskResponse("")),
                unarySuccessDecoder(),
                unaryErrorDecoder(),
                unaryResponse(TransportOutcome.success, "application/custom", ImmutableBytes.EMPTY),
            )
        // The empty text stays empty. No finish reason is invented.
        assertEquals(OutputStatus.unknown, output.status)
        assertEquals("", output.text)
        assertNull(output.finishReason)
    }

    /**
     * Rejects a success content type outside the plan before either decoder runs.
     */
    @Test
    fun rejectsAMismatchedContentType() {
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val adapter = unaryAdapter(ParsedTaskResponse("unused"))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    adapter,
                    success,
                    error,
                    unaryResponse(TransportOutcome.success, "text/plain", ImmutableBytes.EMPTY),
                )
            }
        assertEquals("content_type_mismatch", thrown.error.code)
        assertEquals(ErrorCategory.protocol, thrown.error.category)
        assertEquals(InteractionPhase.decoding, thrown.error.phase)
        assertEquals("The response content type does not match the plan.", thrown.error.message)
        assertTrue(!thrown.error.message.contains("text/plain"))
        assertTrue(success.bodies.isEmpty())
        assertTrue(error.bodies.isEmpty())
        assertTrue(adapter.responsePayloads.isEmpty())
    }

    /**
     * Parses a service error with the error decoder and ignores the success content type.
     */
    @Test
    fun parsesAServiceErrorWithTheErrorDecoder() {
        val body = ImmutableBytes.copyOf("error".encodeToByteArray())
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val failure = unaryServiceFailure()
        val adapter = unaryAdapter(ParsedTaskResponse("unused"), failure)
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    adapter,
                    success,
                    error,
                    unaryResponse(TransportOutcome.serviceError, "text/html", body),
                )
            }
        // The error body is decoded even though its content type is not the planned success type.
        assertSame(failure, thrown.error)
        assertEquals(listOf(body), error.bodies)
        assertTrue(success.bodies.isEmpty())
        assertEquals(OpenIdentifier.of("protocol.error"), adapter.errorPayloads.single().typeId)
        assertTrue(adapter.responsePayloads.isEmpty())
    }

    /**
     * Stops an outcome other than success or service error before decoding.
     */
    @Test
    fun rejectsAnUnexpectedOutcome() {
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    unaryAdapter(ParsedTaskResponse("unused")),
                    success,
                    error,
                    unaryResponse(TransportOutcome.transportError, "application/custom", ImmutableBytes.EMPTY),
                )
            }
        assertEquals(ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME, thrown.error.code)
        assertEquals(ErrorCategory.modelService, thrown.error.category)
        assertEquals(InteractionPhase.transport, thrown.error.phase)
        assertEquals("The transport outcome was not a successful response.", thrown.error.message)
        assertTrue(success.bodies.isEmpty())
        assertTrue(error.bodies.isEmpty())
    }

    /**
     * Hides a transport exception and does not decode.
     */
    @Test
    fun hidesATransportFailure() {
        val secret = "socket-secret"
        val success = unarySuccessDecoder()
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    unaryAdapter(ParsedTaskResponse("unused")),
                    success,
                    unaryErrorDecoder(),
                    FakeTransport { _, _ ->
                        // The message stands in for a detail that must not be stored.
                        throw IllegalStateException(secret)
                    },
                )
            }
        assertEquals(ModelInteractionErrorCodes.TRANSPORT_FAILED, thrown.error.code)
        assertEquals(ErrorCategory.network, thrown.error.category)
        assertEquals(InteractionPhase.transport, thrown.error.phase)
        assertEquals("The transport could not complete the request.", thrown.error.message)
        assertNull(thrown.error.cause)
        assertTrue(!thrown.error.message.contains(secret))
        assertTrue(success.bodies.isEmpty())
    }

    /**
     * Keeps an adapter parse failure after the success decoder has run.
     */
    @Test
    fun throwsTheAdapterParseFailure() {
        val parseFailure = unaryServiceFailure()
        val success = unarySuccessDecoder()
        val error = unaryErrorDecoder()
        val thrown =
            assertFailsWith<ModelInteractionException> {
                run(
                    unaryAdapter(ParsedTaskResponse("unused"), responseFailure = parseFailure),
                    success,
                    error,
                    unaryResponse(TransportOutcome.success, "application/custom", ImmutableBytes.EMPTY),
                )
            }
        assertSame(parseFailure, thrown.error)
        assertEquals(1, success.bodies.size)
        assertTrue(error.bodies.isEmpty())
    }

    /**
     * Completes a send-only server stream without the success decoder.
     */
    @Test
    fun completesASendOnlyServerStreamWithoutTheSuccessDecoder() {
        val success = unarySuccessDecoder()
        val adapter = unaryAdapter(ParsedTaskResponse("streamed", OpenIdentifier.of("stop")))
        val transport = unaryResponse(TransportOutcome.success, "text/plain", ImmutableBytes.EMPTY)
        val output =
            run(
                adapter,
                success,
                unaryErrorDecoder(),
                transport,
                InteractionMode.serverStream,
                FakeServerStreamReader(OpenIdentifier.of("protocol.stream.custom"), "aggregate"),
            )
        // The reader type id is kept. A non-plan content type does not select the success decoder.
        assertEquals("streamed", output.text)
        assertEquals(OutputStatus.completed, output.status)
        assertEquals(OpenIdentifier.of("protocol.stream.custom"), adapter.responsePayloads.single().typeId)
        assertEquals("aggregate", adapter.responsePayloads.single().value)
        assertTrue(success.bodies.isEmpty())
        assertTrue(transport.openCalls().isEmpty())
    }

    /**
     * Runs one call whose transport returns [transport].
     */
    private fun run(
        adapter: UnaryAdapter,
        success: RecordingDecoder,
        error: RecordingDecoder,
        transport: FakeTransport,
        mode: InteractionMode = InteractionMode.unary,
        reader: ServerStreamReader? = null,
    ): ModelOutput {
        // The handler marks the authorized request so the send can be told from the earlier copy.
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { request, _ ->
                TransportRequest(
                    request.method,
                    request.url,
                    request.headers + HeaderField.of("x-applied", "yes"),
                    request.query,
                    request.body,
                )
            }
        return runBlocking {
            val sent =
                execute(
                    request(),
                    InteractionOptions(
                        deadline = DEADLINE,
                        maxResponseBodyBytes = 2048L,
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                successPayloadDecoder = success,
                                errorPayloadDecoder = error,
                                transport = transport,
                                authorizationHandlers = listOf(handler),
                                serverStreamReader = reader,
                            ),
                    ),
                    mode,
                    componentSources = suppliedComponents(),
                )
            // The deadline and ceiling travel with the authorized request.
            val call = transport.sendCalls().single()
            assertEquals(DEADLINE, call.second.deadline)
            assertEquals(2048L, call.second.maxResponseBodyBytes)
            val applied = call.first.headers.single { header -> header.name == "x-applied" }
            assertEquals("yes", applied.value)
            sent
        }
    }

    /**
     * Returns a request whose authorization kind is api-key.
     */
    private fun request(): ModelRequest {
        // The target is the one the assembled output must keep.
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

/** Deadline that is still in the future for this suite. */
private val DEADLINE: Instant = Instant.parse("2099-01-01T00:00:00Z")

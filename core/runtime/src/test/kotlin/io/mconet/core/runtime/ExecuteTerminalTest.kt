// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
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
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.PayloadDecoder
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeTransport
import io.mconet.testing.RecordingMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Checks the terminal observation and release after a send is attempted.
 */
class ExecuteTerminalTest {
    /**
     * Publishes completion before releasing the response and the context.
     */
    @Test
    fun publishesCompletionBeforeRelease() {
        val monitor = RecordingMonitor()
        val releases = mutableListOf<String>()
        val output =
            runBlocking {
                execute(
                    request(),
                    options(monitor, releases),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        val completed = monitor.events().last()
        // The status is visible. The response text is not copied into the observation.
        assertEquals("interaction.completed", completed.name)
        assertEquals("status=completed", completed.message)
        assertTrue(!completed.message.contains("secret-output"))
        assertEquals("secret-output", output.text)
        assertEquals(listOf("response:2", "context:2"), releases)
    }

    /**
     * Releases after a decode failure and does not copy the thrown text.
     */
    @Test
    fun releasesWhenDecodingFails() {
        val monitor = RecordingMonitor()
        val releases = mutableListOf<String>()
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    execute(
                        request(),
                        options(monitor, releases, success = ThrowingDecoder()),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        val failed = monitor.events().last()
        assertEquals("decoding_failed", thrown.error.code)
        assertEquals("The response could not be decoded.", thrown.error.message)
        assertTrue(!thrown.error.message.contains("decode-secret"))
        assertEquals("interaction.failed", failed.name)
        assertEquals("code=decoding_failed", failed.message)
        assertTrue(!failed.message.contains("decode-secret"))
        assertTrue(monitor.events().none { event -> event.name == "interaction.completed" })
        assertEquals(listOf("response:2", "context:2"), releases)
    }

    /**
     * Releases the context when preparation fails before send.
     */
    @Test
    fun releasesOnlyTheContextWhenPreparationFails() {
        val monitor = RecordingMonitor()
        val releases = mutableListOf<String>()
        assertFailsWith<ModelInteractionException> {
            runBlocking {
                execute(
                    request(),
                    options(monitor, releases).copy(deadline = Instant.fromEpochMilliseconds(0)),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        }
        // No response exists yet, so only the call context is released.
        assertTrue(monitor.events().isEmpty())
        assertEquals(listOf("context:0"), releases)
    }

    /**
     * Does not publish a failure observation when send is cancelled.
     */
    @Test
    fun doesNotPublishFailureWhenSendIsCancelled() {
        val monitor = RecordingMonitor()
        val releases = mutableListOf<String>()
        assertFailsWith<CancellationException> {
            runBlocking {
                execute(
                    request(),
                    options(
                        monitor,
                        releases,
                        transport =
                            FakeTransport { _, _ ->
                                // Cancellation is not an interaction failure.
                                throw CancellationException("stop")
                            },
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        }
        assertEquals(listOf("interaction.request.pre_authorization"), monitor.events().map { event -> event.name })
        assertEquals(listOf("response:1", "context:1"), releases)
    }

    /**
     * Returns options that record [releases] and observe through [monitor].
     */
    private fun options(
        monitor: RecordingMonitor,
        releases: MutableList<String>,
        success: PayloadDecoder = unarySuccessDecoder(),
        transport: FakeTransport = unaryResponse(TransportOutcome.success, "application/custom", ImmutableBytes.EMPTY),
    ): InteractionOptions {
        // Release records how many observations already exist, so order is visible.
        return InteractionOptions(
            monitor = monitor,
            deadline = Instant.parse("2099-01-01T00:00:00Z"),
            maxResponseBodyBytes = 2048L,
            releaseResponse = { releases += "response:${monitor.events().size}" },
            releaseContext = { releases += "context:${monitor.events().size}" },
            components =
                RuntimeComponents(
                    taskProtocolAdapter = unaryAdapter(ParsedTaskResponse("secret-output", OpenIdentifier.of("stop"))),
                    successPayloadDecoder = success,
                    errorPayloadDecoder = unaryErrorDecoder(),
                    transport = transport,
                    authorizationHandlers =
                        listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                ),
        )
    }

    /**
     * Returns a request whose authorization kind is api-key.
     */
    private fun request(): ModelRequest {
        // The target is unused by the terminal observation. The text is the secret checked above.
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
 * Decoder that fails with a message the terminal observation must not copy.
 */
private class ThrowingDecoder : PayloadDecoder {
    /**
     * Identity whose port matches the success plan.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "decoder.throwing",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
            responseTypeId = OpenIdentifier.of("protocol.response"),
        )

    /**
     * Fails before a payload exists.
     */
    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The message stands in for response text and must not be published.
        throw IllegalStateException("decode-secret")
    }
}

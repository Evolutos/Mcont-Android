// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ResponseByteLimits
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeServerStreamReader
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Instant

/**
 * Checks configuration, deadline, and cancellation before any model send.
 */
class ExecuteInteractionTest {
    /**
     * Uses the option mode when it is present, and the entry default otherwise.
     */
    @Test
    fun resolvesModeFromTheOptionsOrTheEntryDefault() {
        val request = textRequest()
        val clientTarget =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.client"),
                protocolId = OpenIdentifier.of("protocol.client"),
                modelName = "client-model",
            )
        val configuration = ModelClientConfiguration(defaultTarget = clientTarget)
        val reader = FakeServerStreamReader(OpenIdentifier.of("protocol.reader"))
        val explicit =
            runBlocking {
                execute(
                    request,
                    InteractionOptions(
                        mode = InteractionMode.serverStream,
                        components = RuntimeComponents(serverStreamReader = reader),
                    ),
                    InteractionMode.unary,
                    configuration,
                )
            }
        val fallback =
            runBlocking {
                execute(request, InteractionOptions(), InteractionMode.of("extension.mode"), configuration)
            }

        // The client target does not replace the request. An extension mode is kept for a later gate.
        assertEquals(InteractionMode.serverStream, explicit.mode)
        assertSame(reader, explicit.serverStreamReader)
        assertEquals(InteractionMode.of("extension.mode"), fallback.mode)
        assertSame(request.target, explicit.request.target)
        assertSame(request.task, explicit.request.task)
        assertNotSame(request, explicit.request)
        assertSame(request, explicit.sourceRequest)
    }

    /**
     * Uses the SDK compatibility default and replaces only the ceilings that were set.
     */
    @Test
    fun resolvesPolicyAndByteCeilingsByField() {
        val options =
            InteractionOptions(
                policy = CompatibilityPolicy.strict,
                maxResponseBodyBytes = 32L,
            )
        val prepared = runBlocking { execute(textRequest(), options, InteractionMode.unary) }

        // One supplied ceiling does not change the other two SDK defaults.
        assertEquals(CompatibilityPolicy.strict, prepared.policy)
        assertEquals(32L, prepared.maxResponseBodyBytes)
        assertEquals(ResponseByteLimits.MAX_STREAMING_ERROR_BODY_BYTES, prepared.maxStreamingErrorBodyBytes)
        assertEquals(ResponseByteLimits.MAX_FRAME_BYTES, prepared.maxFrameBytes)
    }

    /**
     * Keeps the request access layer when the client also has a default.
     */
    @Test
    fun doesNotReplaceRequestAccessWithTheClientDefault() {
        val requestAccess = ServiceAccess(endpoint = UriValue.absolute("https://request.example/v1"))
        val clientAccess = ServiceAccess(endpoint = UriValue.absolute("https://client.example/v1"))
        val request = textRequest(requestAccess)
        val prepared =
            runBlocking {
                execute(
                    request,
                    InteractionOptions(),
                    InteractionMode.unary,
                    ModelClientConfiguration(defaultServiceAccess = clientAccess),
                )
            }

        // Field merging belongs to a later stage. This stage only keeps the request layer.
        assertSame(requestAccess, prepared.request.serviceAccess)
        assertEquals(CompatibilityPolicy.compatible, prepared.policy)
        assertNull(prepared.deadline)
        assertEquals(ResponseByteLimits.MAX_RESPONSE_BODY_BYTES, prepared.maxResponseBodyBytes)
    }

    /**
     * Stops a cancelled caller before validation can replace the cancellation.
     */
    @Test
    fun stopsWhenTheCallerIsAlreadyCancelled() {
        val request =
            textRequest().copy(
                task =
                    ConversationTask(
                        descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                        messages =
                            listOf(
                                TextMessage(
                                    role = OpenIdentifier.of("message.user"),
                                    text = "x",
                                    artifactId = OpenIdentifier.of("artifact.missing"),
                                ),
                            ),
                    ),
            )

        assertFailsWith<CancellationException> {
            runBlocking {
                coroutineContext.job.cancel()
                execute(request, InteractionOptions(), InteractionMode.unary)
            }
        }

        // JobCancellationException is the caller's cancellation. It is not the missing-artifact failure.
    }

    /**
     * Stops when the deadline is already due and keeps a deadline that is still ahead.
     */
    @Test
    fun stopsWhenTheDeadlineHasAlreadyExpired() {
        val expired =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    execute(
                        textRequest(),
                        InteractionOptions(deadline = Instant.DISTANT_PAST),
                        InteractionMode.unary,
                    )
                }
            }
        val future =
            runBlocking {
                execute(
                    textRequest(),
                    InteractionOptions(deadline = Instant.DISTANT_FUTURE),
                    InteractionMode.unary,
                )
            }

        // The expired call names a timeout and does not use the cancellation type.
        assertEquals("timeout", expired.error.code)
        assertEquals("The interaction deadline has expired.", expired.error.message)
        assertEquals(Instant.DISTANT_FUTURE, future.deadline)
    }

    /**
     * Propagates a structural failure from the entry without sending.
     */
    @Test
    fun reportsAStructuralFailureFromTheEntry() {
        val request =
            textRequest().copy(
                task =
                    ConversationTask(
                        descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                        messages =
                            listOf(
                                TextMessage(
                                    role = OpenIdentifier.of("message.user"),
                                    text = "x",
                                    artifactId = OpenIdentifier.of("artifact.missing"),
                                ),
                            ),
                    ),
            )

        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking { execute(request, InteractionOptions(), InteractionMode.unary) }
            }

        // The entry uses the normalization failure. No component is selected.
        assertEquals(ModelInteractionErrorCodes.ARTIFACT_REFERENCE_NOT_FOUND, thrown.error.code)
    }

    /**
     * Fails a server stream that has no reader before any adapter is selected.
     */
    @Test
    fun failsForAMissingReaderBeforeAdapterSelection() {
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    execute(
                        textRequest(),
                        InteractionOptions(mode = InteractionMode.serverStream),
                        InteractionMode.unary,
                    )
                }
            }

        // The code is the reader failure. This path has no adapter to ask.
        assertEquals(ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER, thrown.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
        assertEquals("Text streaming requires a server stream reader.", thrown.error.message)
    }

    /**
     * Uses the call reader when both the call and the client supply one.
     */
    @Test
    fun usesTheCallReaderAheadOfTheClientReader() {
        val callReader = FakeServerStreamReader(OpenIdentifier.of("protocol.call"))
        val clientReader = FakeServerStreamReader(OpenIdentifier.of("protocol.client"))
        val prepared =
            runBlocking {
                execute(
                    textRequest(),
                    InteractionOptions(
                        mode = InteractionMode.serverStream,
                        components = RuntimeComponents(serverStreamReader = callReader),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        components = RuntimeComponents(serverStreamReader = clientReader),
                    ),
                )
            }

        // The call-level instance replaces the client instance. The client reader is not kept.
        assertSame(callReader, prepared.serverStreamReader)
    }

    /**
     * Uses the client reader when the call does not supply one.
     */
    @Test
    fun usesTheClientReaderWhenTheCallOmitsOne() {
        val clientReader = FakeServerStreamReader(OpenIdentifier.of("protocol.client"))
        val prepared =
            runBlocking {
                execute(
                    textRequest(),
                    InteractionOptions(mode = InteractionMode.serverStream),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        components = RuntimeComponents(serverStreamReader = clientReader),
                    ),
                )
            }

        // A null call slot means the client reader is the one that was supplied.
        assertSame(clientReader, prepared.serverStreamReader)
    }

    /**
     * Drops a configured reader unless the resolved mode is a server stream.
     */
    @Test
    fun doesNotRequireAReaderForUnaryOrAnExtensionMode() {
        val reader = FakeServerStreamReader(OpenIdentifier.of("protocol.reader"))
        val unary =
            runBlocking {
                execute(
                    textRequest(),
                    InteractionOptions(components = RuntimeComponents(serverStreamReader = reader)),
                    InteractionMode.unary,
                )
            }
        val extension =
            runBlocking {
                execute(textRequest(), InteractionOptions(), InteractionMode.of("extension.mode"))
            }

        // The snapshot may carry a reader only for a server stream, so these modes keep none.
        assertNull(unary.serverStreamReader)
        assertNull(extension.serverStreamReader)
    }

    /**
     * Returns a text request whose protocol and task type are outside the chat family.
     */
    private fun textRequest(access: ServiceAccess? = null): ModelRequest {
        // The unusual protocol must survive configuration. This helper does not add an image.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        val task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                messages = listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            )
        return ModelRequest(target, task, access)
    }
}

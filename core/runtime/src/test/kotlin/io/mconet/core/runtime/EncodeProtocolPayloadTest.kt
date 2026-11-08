// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.PayloadEncoder
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks that only the protocol payload is encoded.
 */
class EncodeProtocolPayloadTest {
    /**
     * Encodes the payload bytes and does not pass the plan to the encoder.
     */
    @Test
    fun encodesThePayloadOnly() {
        val encoder = RecordingEncoder()
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                payloadEncoder = encoder,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        val seen = prepared.protocolPayload
        // The encoder received the payload value. The plan object is not that argument.
        assertSame(seen, encoder.seen)
        assertEquals("payload", seen.value)
        assertContentEquals(byteArrayOf(9), prepared.encodedPayload.toByteArray())
        assertEquals(1, encoder.calls)
    }

    /**
     * Propagates an encoder failure before a model send.
     */
    @Test
    fun propagatesAnEncoderFailure() {
        val failure =
            ModelInteractionError(
                code = "invalid_request_payload",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.encoding,
                message = "The payload could not be encoded.",
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = supportingAdapter(),
                                    payloadEncoder = RecordingEncoder(failure = failure),
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertSame(failure, thrown.error)
    }

    /**
     * Does not encode when the payload cannot be built.
     */
    @Test
    fun doesNotEncodeWhenThePayloadCannotBeBuilt() {
        val encoder = RecordingEncoder()
        val failure =
            ModelInteractionError(
                code = "invalid_request_payload",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "The protocol payload could not be built.",
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = FailingBuildAdapter(failure),
                                    payloadEncoder = encoder,
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertSame(failure, thrown.error)
        assertEquals(0, encoder.calls)
        assertNull(encoder.seen)
    }

    /**
     * Rethrows cancellation from the encoder.
     */
    @Test
    fun rethrowsCancellationFromTheEncoder() {
        assertFailsWith<CancellationException> {
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                payloadEncoder = RecordingEncoder(cancel = true),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        }
    }

    /**
     * Returns a text request with complete service access.
     */
    private fun request(): ModelRequest {
        // No image is required. Encoding follows a successful build.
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
     * Returns an adapter that builds a payload whose value is the word payload.
     */
    private fun supportingAdapter(): TaskProtocolAdapter {
        // The scripted payload is what the encoder must receive. This adapter does not encode.
        return io.mconet.testing.FakeTaskProtocolAdapter(
            supported = true,
            plan = plan(),
            parsed = ParsedTaskResponse(""),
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
     * Returns a plan whose request port matches the recording encoder.
     */
    private fun plan(): ProtocolExecutionPlan {
        // The media type is not JSON. Encoding still receives only the payload.
        return ProtocolExecutionPlan(
            method = "POST",
            path = "/v1/custom",
            primaryMediaType = "application/custom",
            structuredSuffix = null,
            requestTypeId = OpenIdentifier.of("protocol.request"),
            successTypeId = OpenIdentifier.of("protocol.response"),
            errorTypeId = OpenIdentifier.of("protocol.error"),
            capabilities = emptySet(),
            bodySigningMode = "none",
        )
    }

    /**
     * Authorization present so resolution can reach encoding.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

/**
 * Encoder that records the payload and can fail before returning bytes.
 */
private class RecordingEncoder(
    private val failure: ModelInteractionError? = null,
    private val cancel: Boolean = false,
) : PayloadEncoder {
    /** Payload received by the last encode, when one happened. */
    var seen: ErasedRuntimeValue? = null

    /** Times encode was called. */
    var calls: Int = 0

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "encoder.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
            requestTypeId = OpenIdentifier.of("protocol.request"),
        )

    /**
     * Records [value] and returns one fixed byte, or fails as configured.
     */
    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // The argument is the payload. This method has no plan parameter to encode.
        calls += 1
        seen = value
        if (cancel) {
            throw CancellationException("stopped")
        }
        val error = failure
        if (error != null) {
            throw ModelInteractionException(error)
        }
        return ImmutableBytes.copyOf(byteArrayOf(9))
    }
}

/**
 * Adapter that plans successfully and fails while building the payload.
 */
private class FailingBuildAdapter(
    private val failure: ModelInteractionError,
) : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "adapter.failing-build",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Accepts the call so planning is reached.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // Direct selection uses this flag. The target is not matched to a protocol.
        return true
    }

    /**
     * Returns a plan so the failure can happen at build time.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The plan exists. Encoding must still wait for a payload.
        return ProcessingResult.Success(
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
        )
    }

    /**
     * Returns the configured build failure.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // No payload is produced, so the encoder must not run.
        return ProcessingResult.Failure(failure)
    }

    /**
     * Returns an unused parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // Encoding does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // Encoding does not classify a response.
        return failure
    }
}

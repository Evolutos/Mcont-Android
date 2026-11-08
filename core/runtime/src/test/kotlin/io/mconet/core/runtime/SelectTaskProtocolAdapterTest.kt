// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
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
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ModelIntegrationResolver
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeServerStreamReader
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks direct-adapter selection and the integration resolver branch.
 *
 * A rejected adapter must not call the resolver or prepare a plan. A missing
 * reader must fail before `supports`.
 */
class SelectTaskProtocolAdapterTest {
    /**
     * Keeps an injected adapter that supports the call and then prepares its plan once.
     */
    @Test
    fun usesASupportingAdapterAndPreparesItsPlan() {
        val adapter = recordingAdapter(supported = true)
        val resolver = recordingResolver(ProcessingResult.Success(recordingAdapter(supported = true)))
        val request = request()
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    InteractionOptions(
                        mode = InteractionMode.serverStream,
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                modelIntegrationResolver = resolver,
                                serverStreamReader =
                                    FakeServerStreamReader(OpenIdentifier.of("protocol.reader")),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.test"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }

        // supports sees the task descriptor and the resolved mode. The resolver stays idle.
        assertSame(adapter, prepared.taskProtocolAdapter)
        assertEquals(1, adapter.supportsCalls)
        assertSame(request.task.descriptor, adapter.lastTask)
        assertEquals(InteractionMode.serverStream, adapter.lastMode)
        assertEquals(1, adapter.preparePlanCalls)
        assertEquals(0, resolver.calls)
    }

    /**
     * Rejects an injected adapter without calling the resolver or preparing a plan.
     */
    @Test
    fun doesNotCallTheResolverWhenSupportsReturnsFalse() {
        val adapter = recordingAdapter(supported = false)
        val resolver = recordingResolver(ProcessingResult.Success(recordingAdapter(supported = true)))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = adapter,
                                    modelIntegrationResolver = resolver,
                                ),
                        ),
                        InteractionMode.unary,
                    )
                }
            }

        // The stable code stops the call. preparePlan and the resolver are not reached.
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION, thrown.error.code)
        assertEquals(ErrorCategory.unsupportedFeature, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
        assertEquals(1, adapter.supportsCalls)
        assertEquals(0, adapter.preparePlanCalls)
        assertEquals(0, resolver.calls)
        assertTrue(!thrown.error.message.contains("protocol.vendor.custom"))
    }

    /**
     * Uses the resolver only when no adapter was injected.
     */
    @Test
    fun usesTheResolverWhenNoAdapterIsInjected() {
        val resolved = recordingAdapter(supported = true)
        val resolver = recordingResolver(ProcessingResult.Success(resolved))
        val request = request()
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                modelIntegrationResolver = resolver,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.test"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }

        // The resolver receives the task descriptor. Its adapter is not asked supports.
        assertSame(resolved, prepared.taskProtocolAdapter)
        assertEquals(1, resolver.calls)
        assertSame(request.task.descriptor, resolver.lastTask)
        assertEquals(InteractionMode.unary, resolver.lastMode)
        assertEquals(0, resolved.supportsCalls)
        assertEquals(1, resolved.preparePlanCalls)
    }

    /**
     * Propagates a resolver failure and does not prepare a plan.
     */
    @Test
    fun propagatesAResolverFailure() {
        val failure =
            ModelInteractionError(
                code = ModelInteractionErrorCodes.AMBIGUOUS_MODEL_INTEGRATION,
                category = ErrorCategory.invalidComponentConfiguration,
                phase = InteractionPhase.resolution,
                message = "More than one integration matched.",
            )
        val resolver = recordingResolver(ProcessingResult.Failure(failure))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(components = RuntimeComponents(modelIntegrationResolver = resolver)),
                        InteractionMode.unary,
                    )
                }
            }

        // The resolver's own error is kept. There is no adapter left to prepare.
        assertSame(failure, thrown.error)
        assertEquals(1, resolver.calls)
    }

    /**
     * Fails when neither an adapter nor a resolver was supplied.
     */
    @Test
    fun failsWhenNeitherAdapterNorResolverIsSupplied() {
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking { prepareInteraction(request(), InteractionOptions(), InteractionMode.unary) }
            }

        // Missing integration is a configuration failure. The protocol is not treated as unsupported.
        assertEquals(ModelInteractionErrorCodes.MISSING_MODEL_INTEGRATION, thrown.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
    }

    /**
     * Prefers the call adapter and does not ask the client adapter.
     */
    @Test
    fun prefersTheCallAdapterOverTheClientAdapter() {
        val callAdapter = recordingAdapter(supported = true)
        val clientAdapter = recordingAdapter(supported = true)
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = callAdapter,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.test"))),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        components = RuntimeComponents(taskProtocolAdapter = clientAdapter),
                    ),
                    componentSources = suppliedComponents(),
                )
            }

        // The client adapter is covered by the call adapter, so its supports method is not used.
        assertSame(callAdapter, prepared.taskProtocolAdapter)
        assertEquals(1, callAdapter.supportsCalls)
        assertEquals(0, clientAdapter.supportsCalls)
    }

    /**
     * Fails for a missing reader before the injected adapter is asked.
     */
    @Test
    fun doesNotAskSupportsWhenTheServerStreamReaderIsMissing() {
        val adapter = recordingAdapter(supported = true)
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            mode = InteractionMode.serverStream,
                            components = RuntimeComponents(taskProtocolAdapter = adapter),
                        ),
                        InteractionMode.unary,
                    )
                }
            }

        // The reader failure is earlier than supports, so the adapter records no call.
        assertEquals(ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER, thrown.error.code)
        assertEquals(0, adapter.supportsCalls)
        assertEquals(0, adapter.preparePlanCalls)
    }

    /**
     * Returns a request whose protocol and task type are outside the chat family.
     */
    private fun request(): ModelRequest {
        // The descriptor is what supports and the resolver must receive unchanged.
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
        return ModelRequest(target, task, completeAccess())
    }

    /**
     * Returns access that has both fields the default resolver requires.
     */
    private fun completeAccess(): ServiceAccess {
        // Success paths now resolve access. This layer supplies the two required fields.
        return ServiceAccess(
            endpoint = UriValue.absolute("https://vendor.example/v1"),
            authorization = TestAuthorization,
        )
    }

    /**
     * Authorization description used only to complete a service-access layer.
     */
    private object TestAuthorization : Authorization {
        /**
         * Scheme that no handler is asked to apply in these tests.
         */
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.test")
    }

    /**
     * Returns an adapter that records supports and preparePlan.
     */
    private fun recordingAdapter(supported: Boolean): RecordingAdapter {
        // The scripted plan is present only because the adapter type requires one. It is not prepared.
        return RecordingAdapter(supported)
    }

    /**
     * Returns a resolver that records its one call and returns [result].
     */
    private fun recordingResolver(result: ProcessingResult<TaskProtocolAdapter>): RecordingResolver {
        // The result is returned as supplied, including a failure.
        return RecordingResolver(result)
    }
}

/**
 * Adapter that counts supports and preparePlan.
 *
 * The other operations are unused by this stage. [supports] returns the
 * configured flag and stores the task and mode it was given.
 */
private class RecordingAdapter(
    private val supported: Boolean,
) : TaskProtocolAdapter {
    /** Times [supports] was called. */
    var supportsCalls: Int = 0

    /** Times [preparePlan] was called. */
    var preparePlanCalls: Int = 0

    /** Last task passed to [supports]. */
    var lastTask: TaskDescriptor? = null

    /** Last mode passed to [supports]. */
    var lastMode: InteractionMode? = null

    /**
     * Identity of this recording adapter.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records the call and returns the configured flag.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // The stored task is the one the runtime must pass from the request.
        supportsCalls += 1
        lastTask = task
        lastMode = mode
        return supported
    }

    /**
     * Records a preparePlan call that this stage must not make.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // A call here means selection prepared a plan too early.
        preparePlanCalls += 1
        return ProcessingResult.Success(plan())
    }

    /**
     * Returns an unused request plan.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // Selection does not build a request. The result exists to complete the interface.
        return ProcessingResult.Success(
            ProtocolRequestPlan(ErasedRuntimeValue(plan.requestTypeId, "payload"), plan),
        )
    }

    /**
     * Returns an unused parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // Selection does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // Selection does not parse an error payload.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }

    /**
     * Returns the scripted plan stored for an unexpected preparePlan call.
     */
    private fun plan(): ProtocolExecutionPlan {
        // The media type is custom so this plan is not an OpenAI plan.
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
}

/**
 * Resolver that counts calls and returns a fixed result.
 */
private class RecordingResolver(
    private val result: ProcessingResult<TaskProtocolAdapter>,
) : ModelIntegrationResolver {
    /** Times [resolve] was called. */
    var calls: Int = 0

    /** Last task passed to [resolve]. */
    var lastTask: TaskDescriptor? = null

    /** Last mode passed to [resolve]. */
    var lastMode: InteractionMode? = null

    /**
     * Identity of this recording resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "integration.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records the call and returns the configured result.
     */
    override fun resolve(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): ProcessingResult<TaskProtocolAdapter> {
        // The task descriptor and mode are the values the runtime must pass through.
        calls += 1
        lastTask = task
        lastMode = mode
        return result
    }
}

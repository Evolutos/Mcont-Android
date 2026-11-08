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
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks that planning reads the merged request copy and then applies the mode gate.
 *
 * The caller's request stays unchanged. `preparePlan` is one call and does not
 * receive a credential. A planning failure is kept even when the mode is outside
 * unary and server stream.
 */
class PrepareExecutionPlanTest {
    /**
     * Writes the merged access onto the copy that `preparePlan` receives.
     */
    @Test
    fun plansTheMergedCopyAndLeavesTheOriginalRequest() {
        val requestAccess =
            ServiceAccess(
                endpoint = UriValue.absolute("https://request.example/v1"),
                authorization = PlanAuthorization,
            )
        val request = textRequest(requestAccess)
        val plan = executionPlan()
        val adapter = PlanningAdapter(ProcessingResult.Success(plan))
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    InteractionOptions(
                        policy = CompatibilityPolicy.strict,
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.plan"))),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(defaultServiceAccess = ServiceAccess(apiVersion = "client")),
                    componentSources = suppliedComponents(),
                )
            }

        // The copy has the client version. The caller's request still has only its own layer.
        assertSame(request, prepared.sourceRequest)
        assertSame(requestAccess, request.serviceAccess)
        assertNotSame(request, prepared.request)
        assertSame(request.target, prepared.request.target)
        assertSame(request.task, prepared.request.task)
        assertSame(prepared.resolvedServiceAccess, prepared.request.serviceAccess)
        assertEquals("client", prepared.request.serviceAccess?.apiVersion)
        assertSame(prepared.request, adapter.plannedRequest)
        assertEquals(InteractionMode.unary, adapter.plannedMode)
        assertEquals(CompatibilityPolicy.strict, adapter.plannedPolicy)
        assertEquals(1, adapter.preparePlanCalls)
        assertEquals(1, adapter.buildRequestCalls)
        assertSame(plan, prepared.executionPlan)
        assertSame(prepared.request, adapter.builtRequest)
    }

    /**
     * Plans a server stream with the same merged copy.
     */
    @Test
    fun plansAServerStream() {
        val plan = executionPlan()
        val adapter = PlanningAdapter(ProcessingResult.Success(plan))
        val prepared =
            runBlocking {
                prepareInteraction(
                    textRequest(completeAccess()),
                    InteractionOptions(
                        mode = InteractionMode.serverStream,
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                serverStreamReader = FakeServerStreamReader(OpenIdentifier.of("protocol.reader")),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.plan"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }

        // server_stream is inside the gate, so the plan is kept and the payload is built once.
        assertEquals(InteractionMode.serverStream, adapter.plannedMode)
        assertEquals(1, adapter.preparePlanCalls)
        assertEquals(1, adapter.buildRequestCalls)
        assertSame(plan, prepared.executionPlan)
        assertSame(plan, adapter.builtPlan)
    }

    /**
     * Propagates a planning failure before the mode gate can replace it.
     */
    @Test
    fun propagatesAPlanningFailure() {
        val failure =
            ModelInteractionError(
                code = ModelInteractionErrorCodes.MISSING_AUTHORIZATION,
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.resolution,
                message = "The planned request has no authorization description.",
            )
        val adapter = PlanningAdapter(ProcessingResult.Failure(failure))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        textRequest(completeAccess()),
                        InteractionOptions(
                            mode = InteractionMode.of("extension.secret"),
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = adapter,
                                    authorizationHandlers =
                                        listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.plan"))),
                                ),
                        ),
                        InteractionMode.unary,
                    )
                }
            }

        // The adapter's failure wins. The mode gate does not run after a failed plan.
        assertSame(failure, thrown.error)
        assertEquals(1, adapter.preparePlanCalls)
        assertEquals(0, adapter.buildRequestCalls)
    }

    /**
     * Rejects a mode outside unary and server stream after a plan is produced.
     */
    @Test
    fun rejectsAnUnsupportedModeAfterPlanning() {
        val adapter = PlanningAdapter(ProcessingResult.Success(executionPlan()))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        textRequest(completeAccess()),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = adapter,
                                    authorizationHandlers =
                                        listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.plan"))),
                                ),
                        ),
                        InteractionMode.of("extension.secret"),
                    )
                }
            }

        // The plan was produced once. The message names the supported modes and not the rejected id.
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_INTERACTION_MODE, thrown.error.code)
        assertEquals(ErrorCategory.invalidRequest, thrown.error.category)
        assertEquals(InteractionPhase.validation, thrown.error.phase)
        assertEquals("Text interaction supports unary and server_stream.", thrown.error.message)
        assertFalse(thrown.error.message.contains("extension.secret"))
        assertEquals(1, adapter.preparePlanCalls)
        assertTrue(adapter.plannedRequest?.serviceAccess != null)
        assertEquals(0, adapter.buildRequestCalls)
    }

    /**
     * Returns a text request that carries [access].
     */
    private fun textRequest(access: ServiceAccess): ModelRequest {
        // The protocol is outside the chat family. Planning receives this request's copy.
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

    /**
     * Returns access that satisfies the default resolver.
     */
    private fun completeAccess(): ServiceAccess {
        // Endpoint and authorization are the two fields the default merger requires.
        return ServiceAccess(
            endpoint = UriValue.absolute("https://vendor.example/v1"),
            authorization = PlanAuthorization,
        )
    }

    /**
     * Returns the plan a successful adapter hands back.
     */
    private fun executionPlan(): ProtocolExecutionPlan {
        // The plan is only stored. This test does not encode it or sign its body.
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
     * Authorization description present so planning can run.
     */
    private object PlanAuthorization : Authorization {
        /**
         * Scheme that no handler is asked to apply.
         */
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.plan")
    }
}

/**
 * Adapter that records the one planning call and returns a fixed result.
 */
private class PlanningAdapter(
    private val result: ProcessingResult<ProtocolExecutionPlan>,
) : TaskProtocolAdapter {
    /** Times [preparePlan] was called. */
    var preparePlanCalls: Int = 0

    /** Times [buildRequest] was called. */
    var buildRequestCalls: Int = 0

    /** Request supplied to [buildRequest], when that call happened. */
    var builtRequest: ModelRequest? = null

    /** Plan supplied to [buildRequest], when that call happened. */
    var builtPlan: ProtocolExecutionPlan? = null

    /** Request received by the last [preparePlan] call. */
    var plannedRequest: ModelRequest? = null

    /** Mode received by the last [preparePlan] call. */
    var plannedMode: InteractionMode? = null

    /** Policy received by the last [preparePlan] call. */
    var plannedPolicy: CompatibilityPolicy? = null

    /**
     * Identity of this planning adapter.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "protocol.planning",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Accepts the call so planning can run.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // Selection only needs a true answer. The recorded plan call is the later stage.
        return true
    }

    /**
     * Records the planning inputs and returns the configured result.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The request is the copy the runtime must pass. This method reads no credential.
        preparePlanCalls += 1
        plannedRequest = request
        plannedMode = mode
        plannedPolicy = policy
        return result
    }

    /**
     * Records one payload build and returns the same [plan] instance.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The request is the copy after image reading. This method does not encode it.
        buildRequestCalls += 1
        builtRequest = request
        builtPlan = plan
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
        // Planning does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // Planning does not parse an error payload.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImageArtifact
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
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * Checks that the unencoded payload is built from the validated plan.
 */
class BuildProtocolRequestTest {
    /**
     * Keeps the validated plan when the adapter returns a different one.
     */
    @Test
    fun keepsTheValidatedPlanAndThePayload() {
        val validated = plan(path = "/v1/validated")
        val replacement = plan(path = "/v1/replacement")
        val imageId = OpenIdentifier.of("artifact.inline")
        val adapter =
            BuildingAdapter(validated) { request, receivedPlan ->
                assertSame(validated, receivedPlan)
                val artifacts = request.task.artifacts
                assertIs<ImageArtifact.Inline>(artifacts.single())
                ProcessingResult.Success(
                    ProtocolRequestPlan(
                        ErasedRuntimeValue(receivedPlan.requestTypeId, "body"),
                        replacement,
                    ),
                )
            }
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(imageId),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        // The payload is stored. The replacement plan is not the plan later stages send.
        assertSame(validated, prepared.executionPlan)
        assertNotSame(replacement, prepared.executionPlan)
        assertEquals("body", prepared.protocolPayload.value)
        assertEquals(1, adapter.buildRequestCalls)
    }

    /**
     * Propagates a build failure before a model send.
     */
    @Test
    fun propagatesABuildFailure() {
        val failure =
            ModelInteractionError(
                code = "invalid_request_payload",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "The protocol payload could not be built.",
            )
        val adapter =
            BuildingAdapter(plan(path = "/v1/validated")) { _, _ ->
                ProcessingResult.Failure(failure)
            }
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(null),
                        InteractionOptions(components = RuntimeComponents(taskProtocolAdapter = adapter)),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertSame(failure, thrown.error)
        assertEquals(1, adapter.buildRequestCalls)
    }

    /**
     * Returns a request that optionally carries one inline image.
     */
    private fun request(imageId: OpenIdentifier?): ModelRequest {
        // A present image must still be inline when buildRequest sees the request.
        val artifacts =
            if (imageId == null) {
                emptyList()
            } else {
                listOf(ImageArtifact.Inline(imageId, ImmutableBytes.copyOf(byteArrayOf(1)), "image/png"))
            }
        val messages =
            if (imageId == null) {
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello"))
            } else {
                listOf(TextMessage(OpenIdentifier.of("message.user"), "see", imageId))
            }
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        return ModelRequest(
            target,
            ConversationTask(TaskDescriptor(OpenIdentifier.of("task.vendor.custom")), messages, artifacts),
            ServiceAccess(UriValue.parse("https://api.example/v1"), TestAuthorization),
        )
    }

    /**
     * Returns a plan whose path distinguishes one instance from another.
     */
    private fun plan(path: String): ProtocolExecutionPlan {
        // Ports match the supplied SDK components. The body is not signed.
        return ProtocolExecutionPlan(
            method = "POST",
            path = path,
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
     * Authorization present so service access resolution can finish.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

/**
 * Adapter that returns a scripted payload for one validated plan.
 */
private class BuildingAdapter(
    private val validated: ProtocolExecutionPlan,
    private val onBuild: (ModelRequest, ProtocolExecutionPlan) -> ProcessingResult<ProtocolRequestPlan>,
) : TaskProtocolAdapter {
    /** Times [buildRequest] was called. */
    var buildRequestCalls: Int = 0

    override val descriptor =
        ComponentDescriptor(
            name = "adapter.build",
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
        // This adapter is selected directly. The arguments are not filtered here.
        return true
    }

    /**
     * Returns the validated plan.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // The plan is the instance the runtime must keep after buildRequest.
        return ProcessingResult.Success(validated)
    }

    /**
     * Records the call and returns the scripted payload.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The count proves the build ran once. The script chooses the payload and any returned plan.
        buildRequestCalls += 1
        return onBuild(request, plan)
    }

    /**
     * Returns an unused parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // Building a request does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // Building a request does not classify a response.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }
}

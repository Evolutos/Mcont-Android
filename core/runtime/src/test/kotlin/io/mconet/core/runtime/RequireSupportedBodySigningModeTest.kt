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
import kotlin.test.assertTrue

/**
 * Checks that only the `none` body-signing mode reaches handler application.
 */
class RequireSupportedBodySigningModeTest {
    /**
     * Accepts `none` and applies the selected handler once.
     */
    @Test
    fun acceptsNoneAndAppliesTheHandlerOnce() {
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        runBlocking {
            prepareInteraction(
                request(),
                options(handler, validatedMode = "none", returnedMode = "hmac-secret"),
                InteractionMode.unary,
                componentSources = suppliedComponents(),
            )
        }
        // The replacement plan's mode is ignored. The selected handler is applied once.
        assertEquals(1, handler.applications().size)
    }

    /**
     * Rejects another mode before the handler can apply it.
     */
    @Test
    fun rejectsAnotherModeWithoutApplyingTheHandler() {
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val rejected = "buffered_digest:signing-secret"
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        options(handler, validatedMode = rejected, returnedMode = "none"),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        // The validated mode fails the gate. The returned plan said none and is not used.
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING, thrown.error.code)
        assertEquals(ErrorCategory.unsupportedFeature, thrown.error.category)
        assertEquals(InteractionPhase.authorization, thrown.error.phase)
        assertEquals("Body signing is not supported.", thrown.error.message)
        assertTrue(!thrown.error.message.contains(rejected))
        assertTrue(!thrown.error.message.contains("signing-secret"))
        assertEquals(0, handler.applications().size)
    }

    /**
     * Rejects a mode that differs from `none` only by case.
     */
    @Test
    fun rejectsADifferentCase() {
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        options(handler, validatedMode = "None", returnedMode = "none"),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING, thrown.error.code)
        assertEquals(0, handler.applications().size)
    }

    /**
     * Returns options whose adapter reports [validatedMode] and then another mode.
     */
    private fun options(
        handler: FakeAuthorizationHandler,
        validatedMode: String,
        returnedMode: String,
    ): InteractionOptions {
        // The handler is selected before the gate, so a failed gate can prove apply did not run.
        return InteractionOptions(
            components =
                RuntimeComponents(
                    taskProtocolAdapter = SigningAdapter(plan(validatedMode), plan(returnedMode)),
                    authorizationHandlers = listOf(handler),
                ),
        )
    }

    /**
     * Returns a request whose authorization kind the handler accepts.
     */
    private fun request(): ModelRequest {
        // Access is complete so selection runs and the signing gate is reached.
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
     * Returns a plan whose only interesting field is [bodySigningMode].
     */
    private fun plan(bodySigningMode: String): ProtocolExecutionPlan {
        // Ports match the supplied components. The mode is what the gate reads.
        return ProtocolExecutionPlan(
            method = "POST",
            path = "/v1/custom",
            primaryMediaType = "application/custom",
            structuredSuffix = null,
            requestTypeId = OpenIdentifier.of("protocol.request"),
            successTypeId = OpenIdentifier.of("protocol.response"),
            errorTypeId = OpenIdentifier.of("protocol.error"),
            capabilities = emptySet(),
            bodySigningMode = bodySigningMode,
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
 * Adapter that plans one mode and returns a payload paired with another plan.
 */
private class SigningAdapter(
    private val validated: ProtocolExecutionPlan,
    private val returned: ProtocolExecutionPlan,
) : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "adapter.signing",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Accepts the call so the signing gate can run.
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
     * Returns the plan whose body-signing mode the runtime must check.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // This instance is the validated plan. A later build cannot replace its mode.
        return ProcessingResult.Success(validated)
    }

    /**
     * Returns a payload paired with a plan the runtime must ignore.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The returned mode is a decoy. The gate reads the validated plan.
        return ProcessingResult.Success(
            ProtocolRequestPlan(ErasedRuntimeValue(plan.requestTypeId, "payload"), returned),
        )
    }

    /**
     * Returns an unused parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // The signing gate does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // The signing gate does not classify a response.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }
}

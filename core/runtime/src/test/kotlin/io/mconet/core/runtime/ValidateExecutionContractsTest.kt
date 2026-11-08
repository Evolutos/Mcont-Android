// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakePayloadEncoder
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Checks port contracts and required capabilities after the four roles are selected.
 *
 * A missing or different explicit port fails without selecting a lower component.
 * The plan's media type is not required to be JSON.
 */
class ValidateExecutionContractsTest {
    /**
     * Accepts a non-JSON plan when the three ports match and no capability is required.
     */
    @Test
    fun acceptsANonJsonPlanWhenThePortsMatch() {
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter(emptySet()),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.contract"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }

        // application/custom is kept. The type check does not replace it with JSON.
        assertEquals("application/custom", prepared.executionPlan.primaryMediaType)
        assertEquals(null, prepared.executionPlan.structuredSuffix)
    }

    /**
     * Rejects an explicit encoder whose port differs and does not use the SDK encoder.
     */
    @Test
    fun rejectsAnExplicitPortMismatchWithoutFallingBack() {
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = adapter(emptySet()),
                                    payloadEncoder =
                                        FakePayloadEncoder(requestTypeId = OpenIdentifier.of("protocol.other")),
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        val failure = mismatchedTypePort(ENCODER_ROLE)
        val details = assertIs<JsonValue.ObjectValue>(failure.diagnostics.single().details)

        // The SDK encoder has the matching port. It is not used after the explicit mismatch.
        assertEquals(ModelInteractionErrorCodes.COMPONENT_TYPE_MISMATCH, thrown.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, thrown.error.category)
        assertEquals(TYPE_PHASE, thrown.error.phase)
        assertEquals("The selected component does not satisfy the protocol plan.", thrown.error.message)
        assertFalse(thrown.error.message.contains("protocol.other"))
        assertFalse(thrown.error.message.contains("protocol.request"))
        assertEquals(JsonValue.StringValue(ENCODER_ROLE), details["roleId"])
    }

    /**
     * Rejects a selected encoder that does not declare a request port.
     */
    @Test
    fun rejectsAMissingPort() {
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = adapter(emptySet()),
                                    payloadEncoder = FakePayloadEncoder(),
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        val details = assertIs<JsonValue.ObjectValue>(missingTypePort(ENCODER_ROLE).diagnostics.single().details)

        // A missing port is not treated as compatible with the plan's request type.
        assertEquals(ModelInteractionErrorCodes.INVALID_COMPONENT_TYPE_CONTRACT, thrown.error.code)
        assertEquals(TYPE_PHASE, thrown.error.phase)
        assertEquals("Adjacent component type contracts are incompatible.", thrown.error.message)
        assertEquals(JsonValue.StringValue("type_id"), details["aspect"])
        assertFalse(thrown.error.message.contains("protocol.request"))
    }

    /**
     * Rejects a plan capability that none of the four selected components declares.
     */
    @Test
    fun rejectsARequiredCapabilityThatNoSelectedComponentProvides() {
        val capability = OpenIdentifier.of("protocol.stream")
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components = RuntimeComponents(taskProtocolAdapter = adapter(setOf(capability))),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        val details = assertIs<JsonValue.ObjectValue>(unsupportedCapability(capability).diagnostics.single().details)

        // The capability id stays in the diagnostic. The message does not repeat it.
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_CAPABILITY, thrown.error.code)
        assertEquals(ErrorCategory.unsupportedFeature, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
        assertEquals("A required interaction capability is unavailable.", thrown.error.message)
        assertFalse(thrown.error.message.contains("protocol.stream"))
        assertEquals(JsonValue.StringValue("protocol.stream"), details["capabilityId"])
    }

    /**
     * Accepts a required capability declared by the selected encoder.
     */
    @Test
    fun acceptsACapabilityDeclaredByTheSelectedEncoder() {
        val capability = OpenIdentifier.of("protocol.stream")
        val encoder =
            FakePayloadEncoder(
                requestTypeId = OpenIdentifier.of("protocol.request"),
                capabilities = setOf(capability),
            )
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter(setOf(capability)),
                                payloadEncoder = encoder,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.contract"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }

        // The encoder is the provider. The other three components do not need to repeat it.
        assertSame(encoder, prepared.payloadEncoder)
        assertEquals(setOf(capability), prepared.executionPlan.capabilities)
    }

    /**
     * Returns a request that can pass access resolution.
     */
    private fun request(): ModelRequest {
        // The protocol is outside the chat family. The type check reads ports, not this protocol id.
        return ModelRequest(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            ),
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                messages = listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
            ServiceAccess(
                endpoint = UriValue.absolute("https://vendor.example/v1"),
                authorization = ContractAuthorization,
            ),
        )
    }

    /**
     * Returns an adapter whose plan uses [capabilities] and a non-JSON media type.
     */
    private fun adapter(capabilities: Set<OpenIdentifier>): FakeTaskProtocolAdapter {
        // The media type is intentionally not JSON. The ports match the supplied test components.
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
                    capabilities = capabilities,
                    bodySigningMode = "none",
                ),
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
     * Authorization description that completes the request access layer.
     */
    private object ContractAuthorization : Authorization {
        /**
         * Scheme that no handler is asked to apply.
         */
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.contract")
    }
}

/** Phase recorded for a port contract failure. */
private val TYPE_PHASE: InteractionPhase = InteractionPhase.of("component_type_validation")

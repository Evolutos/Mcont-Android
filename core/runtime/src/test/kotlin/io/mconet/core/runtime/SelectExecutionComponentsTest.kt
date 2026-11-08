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
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.Transport
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakePayloadDecoder
import io.mconet.testing.FakePayloadEncoder
import io.mconet.testing.FakeServerStreamReader
import io.mconet.testing.FakeTaskProtocolAdapter
import io.mconet.testing.FakeTransport
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Checks the five-level priority for the encoder, both decoders, and the transport.
 *
 * A direct instance is final. Integration candidates are one tier, and the SDK
 * default is used only when the higher tiers are absent. The reader is not
 * selected by this priority.
 */
class SelectExecutionComponentsTest {
    /**
     * Keeps an interaction instance and does not inspect a conflicting lower tier.
     */
    @Test
    fun keepsTheInteractionInstanceWithoutInspectingLowerTiers() {
        val interaction = FakePayloadEncoder()
        val selected =
            selectSingleComponent(
                ENCODER_ROLE,
                interaction,
                FakePayloadEncoder(),
                listOf(FakePayloadEncoder(), FakePayloadEncoder()),
                FakePayloadEncoder(),
            )

        // Two integration encoders would be ambiguous if this tier were read. It is not.
        assertSame(interaction, selected)
    }

    /**
     * Uses the client instance when the call omits one, even if integration is ambiguous.
     */
    @Test
    fun keepsTheClientInstanceWhenTheCallOmitsOne() {
        val client = FakePayloadEncoder()
        val selected =
            selectSingleComponent(
                ENCODER_ROLE,
                null,
                client,
                listOf(FakePayloadEncoder(), FakePayloadEncoder()),
                FakePayloadEncoder(),
            )

        // The client instance is final. The integration conflict is not evaluated.
        assertSame(client, selected)
    }

    /**
     * Uses the only integration candidate ahead of the SDK default.
     */
    @Test
    fun usesOneIntegrationCandidateAheadOfTheSdkDefault() {
        val integration = FakePayloadEncoder()
        val sdk = FakePayloadEncoder()
        val selected = selectSingleComponent(ENCODER_ROLE, null, null, listOf(integration), sdk)

        // One integration candidate is a complete tier. The SDK default stays unused.
        assertSame(integration, selected)
    }

    /**
     * Uses the SDK default only after the integration list is empty.
     */
    @Test
    fun usesTheSdkDefaultWhenNoHigherTierExists() {
        val sdk = FakePayloadEncoder()
        val selected = selectSingleComponent(ENCODER_ROLE, null, null, emptyList(), sdk)

        // An empty integration list is omission, not a selected component.
        assertSame(sdk, selected)
    }

    /**
     * Fails a role that has two integration candidates and does not use the SDK default.
     */
    @Test
    fun rejectsSeveralIntegrationCandidates() {
        val failure = ambiguousSelection(ENCODER_ROLE, 2)
        val thrown =
            assertFailsWith<ModelInteractionException> {
                selectSingleComponent(
                    ENCODER_ROLE,
                    null,
                    null,
                    listOf(FakePayloadEncoder(), FakePayloadEncoder()),
                    FakePayloadEncoder(),
                )
            }
        val details = assertIs<JsonValue.ObjectValue>(failure.diagnostics.single().details)

        // The count is recorded. The message does not name an encoder instance.
        assertEquals(ModelInteractionErrorCodes.AMBIGUOUS_COMPONENT_SELECTION, thrown.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
        assertEquals("Multiple components matched the same required execution role.", thrown.error.message)
        assertEquals(JsonValue.StringValue(ENCODER_ROLE), details["roleId"])
        assertEquals(JsonValue.NumberValue.of(2), details["candidateCount"])
        assertFalse(thrown.error.message.contains("encoder"))
    }

    /**
     * Fails a role that has no component at any tier.
     */
    @Test
    fun rejectsARoleWithNoComponent() {
        val failure = missingComponent(TRANSPORT_ROLE)
        val thrown =
            assertFailsWith<ModelInteractionException> {
                selectSingleComponent<Transport>(TRANSPORT_ROLE, null, null, emptyList(), null)
            }
        val details = assertIs<JsonValue.ObjectValue>(failure.diagnostics.single().details)

        // The role is diagnostic data. The message stays the same for every missing role.
        assertEquals(ModelInteractionErrorCodes.COMPONENT_NOT_FOUND, thrown.error.code)
        assertEquals("No component is available for a required execution role.", thrown.error.message)
        assertEquals(JsonValue.StringValue(TRANSPORT_ROLE), details["roleId"])
        assertFalse(thrown.error.message.contains(TRANSPORT_ROLE))
    }

    /**
     * Selects each of the four roles from a different tier.
     */
    @Test
    fun selectsTheFourRolesIndependently() {
        val encoder = FakePayloadEncoder(requestTypeId = OpenIdentifier.of("protocol.request"))
        val successDecoder =
            FakePayloadDecoder(
                OpenIdentifier.of("payload.success.call"),
                responseTypeId = OpenIdentifier.of("protocol.response"),
            )
        val errorDecoder =
            FakePayloadDecoder(
                OpenIdentifier.of("payload.error.integration"),
                responseTypeId = OpenIdentifier.of("protocol.error"),
            )
        val transport = FakeTransport { _, _ -> error("unused") }
        val reader = FakeServerStreamReader(OpenIdentifier.of("protocol.reader"))
        val selected =
            runBlocking {
                prepareInteraction(
                    requestWithAccess(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                payloadEncoder = encoder,
                                serverStreamReader = reader,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.selection"))),
                            ),
                    ),
                    InteractionMode.serverStream,
                    ModelClientConfiguration(
                        components = RuntimeComponents(successPayloadDecoder = successDecoder),
                    ),
                    componentSources =
                        ExecutionComponentSources(
                            integrationErrorPayloadDecoders = listOf(errorDecoder),
                            sdkPayloadEncoder = FakePayloadEncoder(),
                            sdkSuccessPayloadDecoder = FakePayloadDecoder(OpenIdentifier.of("payload.success.sdk")),
                            sdkErrorPayloadDecoder = FakePayloadDecoder(OpenIdentifier.of("payload.error.sdk")),
                            sdkTransport = transport,
                        ),
                )
            }

        // Each role keeps its own winner. The reader remains the call reader, not a fifth selected role.
        assertSame(encoder, selected.payloadEncoder)
        assertSame(successDecoder, selected.successPayloadDecoder)
        assertSame(errorDecoder, selected.errorPayloadDecoder)
        assertSame(transport, selected.transport)
        assertSame(reader, selected.serverStreamReader)
    }

    /**
     * Does not select components when the mode gate has already failed.
     */
    @Test
    fun doesNotSelectComponentsForAnUnsupportedMode() {
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        requestWithAccess(),
                        InteractionOptions(components = RuntimeComponents(taskProtocolAdapter = supportingAdapter())),
                        InteractionMode.of("extension.secret"),
                        componentSources =
                            ExecutionComponentSources(
                                integrationPayloadEncoders = listOf(FakePayloadEncoder(), FakePayloadEncoder()),
                            ),
                    )
                }
            }

        // Two encoders would be ambiguous if selection ran. The mode gate is earlier.
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_INTERACTION_MODE, thrown.error.code)
    }

    /**
     * Returns a request whose access can pass the default resolver.
     */
    private fun requestWithAccess(): ModelRequest {
        // The helper request from the other tests is not shared. This one only needs a complete access layer.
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
                authorization = SelectionAuthorization,
            ),
        )
    }

    /**
     * Returns an adapter that accepts the call so selection can run.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The scripted plan lets preparePlan succeed. Selection does not encode it.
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
                    capabilities = emptySet(),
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
    private object SelectionAuthorization : Authorization {
        /**
         * Scheme that no handler is asked to apply.
         */
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.selection")
    }
}

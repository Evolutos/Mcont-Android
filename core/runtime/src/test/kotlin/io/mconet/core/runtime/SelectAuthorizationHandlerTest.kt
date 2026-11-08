// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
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
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks handler selection after the snapshot and before a model send.
 */
class SelectAuthorizationHandlerTest {
    /**
     * Returns the one accepting handler and applies only that handler.
     */
    @Test
    fun selectsTheSingleAcceptingHandlerBeforeSend() {
        val other = FakeAuthorizationHandler(OpenIdentifier.of("authorization.other"))
        val match = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                authorizationHandlers = listOf(other, match),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        // The later candidate wins because it is the only match. Only that handler is applied.
        assertSame(match, prepared.authorizationHandler)
        assertEquals(1, match.applications().size)
        assertEquals(0, other.applications().size)
    }

    /**
     * Fails before send when no handler accepts the authorization.
     */
    @Test
    fun failsWhenNoHandlerAcceptsTheAuthorization() {
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.other"))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = supportingAdapter(),
                                    authorizationHandlers = listOf(handler),
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND, thrown.error.code)
        assertEquals(ErrorCategory.authentication, thrown.error.category)
        assertEquals(InteractionPhase.authorization, thrown.error.phase)
        assertEquals("No authorization handler supports the supplied authorization.", thrown.error.message)
        assertTrue(!thrown.error.message.contains("api-key"))
        assertEquals(0, handler.applications().size)
    }

    /**
     * Fails before send when more than one handler accepts the authorization.
     */
    @Test
    fun failsWhenSeveralHandlersAcceptTheAuthorization() {
        val first = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val second = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = supportingAdapter(),
                                    authorizationHandlers = listOf(first, second),
                                ),
                        ),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER, thrown.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, thrown.error.category)
        assertEquals(InteractionPhase.resolution, thrown.error.phase)
        assertEquals("Multiple authorization handlers support the supplied authorization.", thrown.error.message)
        assertEquals(0, first.applications().size)
        assertEquals(0, second.applications().size)
    }

    /**
     * Uses an empty call list instead of the client list.
     */
    @Test
    fun usesAnEmptyCallListInsteadOfTheClientHandlers() {
        val clientHandler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        InteractionOptions(
                            components =
                                RuntimeComponents(
                                    taskProtocolAdapter = supportingAdapter(),
                                    authorizationHandlers = emptyList(),
                                ),
                        ),
                        InteractionMode.unary,
                        ModelClientConfiguration(
                            components = RuntimeComponents(authorizationHandlers = listOf(clientHandler)),
                        ),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND, thrown.error.code)
        assertEquals(0, clientHandler.applications().size)
    }

    /**
     * Returns a request whose authorization kind is api-key.
     */
    private fun request(): ModelRequest {
        // The kind is what the default resolver matches. This request does not carry a credential.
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
     * Returns an adapter that accepts the call.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The plan ports match the supplied components. This test does not send.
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
     * Authorization matched by the accepting handler.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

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
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.AuthorizationHandlerResolver
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TransportRequest
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeServerStreamReader
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks the frozen execution snapshot and the default handler selector.
 *
 * The snapshot keeps the instances already selected. Handler selection runs
 * after the snapshot is stored and does not call [AuthorizationHandler.apply].
 */
class FreezeExecutionSnapshotTest {
    /**
     * Stores the selected instances and keeps a reader only for a server stream.
     */
    @Test
    fun freezesTheSelectedComponents() {
        val adapter = supportingAdapter()
        val reader = FakeServerStreamReader(OpenIdentifier.of("protocol.reader"))
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val unary =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = adapter,
                                authorizationHandlers = listOf(handler),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        val stream =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                serverStreamReader = reader,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                            ),
                    ),
                    InteractionMode.serverStream,
                    componentSources = suppliedComponents(),
                )
            }

        // Unary has no reader. The server stream keeps the same reader and the same plan instance.
        val unarySnapshot = unary.executionComponents
        assertSame(adapter, unarySnapshot.taskProtocolAdapter)
        assertSame(unary.payloadEncoder, unarySnapshot.payloadEncoder)
        assertSame(unary.successPayloadDecoder, unarySnapshot.successPayloadDecoder)
        assertSame(unary.errorPayloadDecoder, unarySnapshot.errorPayloadDecoder)
        assertSame(unary.transport, unarySnapshot.transport)
        assertSame(unary.executionPlan, unarySnapshot.executionPlan)
        assertSame(unary.serviceAccessResolver, unarySnapshot.serviceAccessResolver)
        assertNull(unarySnapshot.serverStreamReader)
        assertSame(reader, stream.executionComponents.serverStreamReader)
        assertIs<DefaultAuthorizationHandlerResolver>(unarySnapshot.authorizationHandlerResolver)
        assertSame(handler, unarySnapshot.authorizationHandlers.single())
        assertSame(handler, unary.authorizationHandler)
    }

    /**
     * Replaces the client handler list with an empty call list and keeps the call resolver.
     */
    @Test
    fun replacesTheClientHandlerListAndResolver() {
        val callResolver = FixedHandlerResolver()
        val clientResolver = FixedHandlerResolver()
        val clientHandler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.client"))
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                authorizationHandlerResolver = callResolver,
                                authorizationHandlers = emptyList(),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        components =
                            RuntimeComponents(
                                authorizationHandlerResolver = clientResolver,
                                authorizationHandlers = listOf(clientHandler),
                            ),
                    ),
                    componentSources = suppliedComponents(),
                )
            }
        val snapshot = prepared.executionComponents

        // An empty call list is explicit. The client handler and resolver are not kept.
        assertSame(callResolver, snapshot.authorizationHandlerResolver)
        assertTrue(snapshot.authorizationHandlers.isEmpty())
        assertEquals(1, callResolver.resolveCalls)
        assertEquals(0, clientResolver.resolveCalls)
        assertSame(callResolver.handler, prepared.authorizationHandler)
    }

    /**
     * Does not ask a handler whether it supports the call while freezing the snapshot.
     */
    @Test
    fun doesNotResolveAHandlerWhileFreezing() {
        val handler = CountingHandler()
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(components = RuntimeComponents(taskProtocolAdapter = supportingAdapter())),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        components = RuntimeComponents(authorizationHandlers = listOf(handler)),
                    ),
                    componentSources = suppliedComponents(),
                )
            }

        // The candidate is stored on the snapshot. Selection after the snapshot asks supports once.
        assertSame(handler, prepared.executionComponents.authorizationHandlers.single())
        assertSame(handler, prepared.authorizationHandler)
        assertEquals(1, handler.supportsCalls)
    }

    /**
     * Returns the one accepting handler and rejects zero or several.
     */
    @Test
    fun selectsExactlyOneAcceptingHandler() {
        val authorization = KindAuthorization(OpenIdentifier.of("authorization.api-key"))
        val match = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val other = FakeAuthorizationHandler(OpenIdentifier.of("authorization.other"))
        val secondMatch = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val resolver = DefaultAuthorizationHandlerResolver()
        val selected = resolver.resolve(authorization, listOf(other, match))
        val missing =
            assertFailsWith<ModelInteractionException> {
                resolver.resolve(authorization, listOf(other))
            }
        val ambiguous =
            assertFailsWith<ModelInteractionException> {
                resolver.resolve(authorization, listOf(match, secondMatch))
            }
        val details = assertIs<JsonValue.ObjectValue>(ambiguousHandlers(2).diagnostics.single().details)

        // The second match is not discarded because it appears later in the list.
        assertSame(match, selected)
        assertEquals(ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND, missing.error.code)
        assertEquals(ErrorCategory.authentication, missing.error.category)
        assertEquals(InteractionPhase.authorization, missing.error.phase)
        assertEquals("No authorization handler supports the supplied authorization.", missing.error.message)
        assertEquals(ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER, ambiguous.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, ambiguous.error.category)
        assertEquals(InteractionPhase.resolution, ambiguous.error.phase)
        assertEquals(JsonValue.NumberValue.of(2), details["candidateCount"])
        assertTrue(!ambiguous.error.message.contains("authorization.api-key"))
    }

    /**
     * Returns a request that can pass access resolution.
     */
    private fun request(): ModelRequest {
        // The protocol is outside the chat family. The snapshot does not inspect it again.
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
                authorization = KindAuthorization(OpenIdentifier.of("authorization.api-key")),
            ),
        )
    }

    /**
     * Returns an adapter whose ports match the supplied test components.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The plan is stored by identity. This helper does not authorize it.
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
}

/**
 * Authorization description distinguished by [kind].
 */
private class KindAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

/**
 * Resolver that records nothing and is never asked to resolve during freezing.
 */
private class FixedHandlerResolver : AuthorizationHandlerResolver {
    /** Times [resolve] was called. */
    var resolveCalls: Int = 0

    /** Handler returned after the snapshot has been stored. */
    val handler: AuthorizationHandler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.fixed"))

    /**
     * Identity of this resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.resolver.fixed",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records the call and returns [handler] without reading the candidate list.
     */
    override fun resolve(
        authorization: Authorization,
        handlers: List<AuthorizationHandler>,
    ): AuthorizationHandler {
        // A call here is the selection step. It is not the snapshot being frozen.
        resolveCalls += 1
        return handler
    }
}

/**
 * Handler that counts support checks.
 */
private class CountingHandler : AuthorizationHandler {
    /** Times [supports] was called. */
    var supportsCalls: Int = 0

    /**
     * Identity of this counting handler.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.counting",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records the check and accepts the description.
     */
    override fun supports(authorization: Authorization): Boolean {
        // Selection after the snapshot asks once. Apply is a later step.
        supportsCalls += 1
        return true
    }

    /**
     * Returns the request unchanged.
     */
    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // Freezing does not call this method. Later application returns the same request.
        return request
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Checks that a resolver returns the one handler it was given.
 */
class AuthorizationHandlerResolverTest {
    /**
     * Returns the only handler without applying it to a request.
     */
    @Test
    fun returnsTheOnlyHandler() {
        val handler = AcceptingHandler()
        val authorization = ResolverKindAuthorization(OpenIdentifier.of("authorization.bearer"))
        val resolver = OnlyHandlerResolver(handler)
        val resolved = resolver.resolve(authorization, listOf(handler))

        // The result is the supplied handler. The resolver does not call apply.
        assertSame(handler, resolved)
        assertEquals(0, handler.applyCount)
    }
}

/**
 * Authorization description that stores only its kind.
 */
private class ResolverKindAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

/**
 * Handler that accepts every description and counts apply calls.
 */
private class AcceptingHandler : AuthorizationHandler {
    /** Kind this handler records as accepted. */
    val acceptedKind: OpenIdentifier = OpenIdentifier.of("authorization.bearer")

    /** Number of times apply has been called. */
    var applyCount: Int = 0

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.accepting",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun supports(authorization: Authorization): Boolean {
        // This handler accepts the description. Selection is the resolver's job.
        return true
    }

    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // A call would mean the resolver applied the description itself.
        applyCount += 1
        return request
    }
}

/**
 * Resolver that returns the one handler it was constructed with.
 */
private class OnlyHandlerResolver(
    private val handler: AcceptingHandler,
) : AuthorizationHandlerResolver {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.resolver.fixed",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun resolve(
        authorization: Authorization,
        handlers: List<AuthorizationHandler>,
    ): AuthorizationHandler {
        // The list must contain this handler once. The description is not applied.
        require(handlers.single() === handler)
        require(authorization.kind == handler.acceptedKind)
        return handler
    }
}

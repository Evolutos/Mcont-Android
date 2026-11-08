// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.TransportRequest

/**
 * Applies the explicit no-credential scheme.
 *
 * [supports] matches only [NoAuthorization.kind]. [apply] returns a new request
 * with the same method, URL, headers, query, and body. It adds no header and
 * does not read a credential. The request it receives is not changed.
 */
class NoAuthorizationHandler : AuthorizationHandler {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "no-authorization-handler",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns whether [authorization] is the no-credential scheme.
     *
     * The comparison uses only the kind. Other fields are not read.
     */
    override fun supports(authorization: Authorization): Boolean {
        // A different scheme is not accepted, even when its kind text is similar.
        return authorization.kind == NoAuthorization.kind
    }

    /**
     * Returns a detached copy of [request] when [authorization] is supported.
     *
     * No credential is read. A different kind fails before a request is returned.
     * The failure text does not include that kind.
     */
    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        if (!supports(authorization)) {
            throw unsupportedAuthorization()
        }
        // Copy the transport fields. The body wrapper is shared because this
        // scheme does not sign or replace those bytes.
        return TransportRequest(
            method = request.method,
            url = request.url,
            headers = request.headers,
            query = request.query,
            body = request.body,
        )
    }
}

/**
 * Returns the failure for a scheme this handler does not apply.
 *
 * The message does not include the foreign kind or a credential.
 */
private fun unsupportedAuthorization(): ModelInteractionException =
    ModelInteractionException(
        ModelInteractionError(
            code = UNSUPPORTED_AUTHORIZATION,
            category = ErrorCategory.authentication,
            phase = InteractionPhase.authorization,
            message = "The no-authorization handler does not support the supplied authorization.",
        ),
    )

/** Scheme this handler refuses. */
private const val UNSUPPORTED_AUTHORIZATION: String = "unsupported_authorization"

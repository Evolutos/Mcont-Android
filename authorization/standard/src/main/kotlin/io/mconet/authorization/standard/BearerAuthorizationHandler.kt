// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.TransportRequest

/**
 * Writes one HTTP Bearer header onto a new request.
 *
 * [supports] matches only [BearerAuthorization]. [apply] reads that source
 * once and appends `authorization` with the value `Bearer` followed by the
 * credential. The input request is not changed. An empty credential or one
 * containing CR or LF is rejected. Failure text does not include the credential.
 * The credential wrapper's own text remains `[REDACTED]`.
 */
class BearerAuthorizationHandler : AuthorizationHandler {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "bearer-authorization-handler",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns whether [authorization] is a bearer credential source.
     */
    override fun supports(authorization: Authorization): Boolean {
        // Another scheme is not asked for a credential.
        return authorization is BearerAuthorization
    }

    /**
     * Returns [request] plus one Bearer authorization header.
     *
     * The credential is placed only in that header value. A credential that
     * cannot stay inside one field does not produce a request.
     */
    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        val described = authorization as? BearerAuthorization ?: throw unsupportedBearer()
        val token = described.credentialSource.getCredential().expose { it }
        if (token.isEmpty()) {
            throw unsafeBearerHeader()
        }
        if (containsBearerLineBreak(token)) {
            throw invalidBearerHeaderValue()
        }
        return TransportRequest(
            method = request.method,
            url = request.url,
            headers = request.headers + HeaderField.of(AUTHORIZATION_HEADER, "$BEARER_SCHEME $token"),
            query = request.query,
            body = request.body,
        )
    }
}

/**
 * Returns whether [value] contains CR or LF.
 */
private fun containsBearerLineBreak(value: String): Boolean = value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0

/**
 * Returns the failure for a scheme this handler does not apply.
 */
private fun unsupportedBearer(): ModelInteractionException =
    bearerFailure(
        code = UNSUPPORTED_BEARER_AUTHORIZATION,
        message = "The bearer handler does not support the supplied authorization.",
    )

/**
 * Returns the failure for a credential that is not a bearer token.
 */
private fun unsafeBearerHeader(): ModelInteractionException =
    bearerFailure(
        code = UNSAFE_BEARER_HEADER,
        message = "Bearer credential cannot be written as one authorization header.",
    )

/**
 * Returns the failure for a credential that would split the header.
 */
private fun invalidBearerHeaderValue(): ModelInteractionException =
    bearerFailure(
        code = INVALID_BEARER_HEADER_VALUE,
        message = "Authorization header value contains a line break.",
    )

/**
 * Builds one bearer authorization failure.
 *
 * The message is fixed. The credential is not attached.
 */
private fun bearerFailure(
    code: String,
    message: String,
): ModelInteractionException =
    ModelInteractionException(
        ModelInteractionError(
            code = code,
            category = ErrorCategory.authentication,
            phase = InteractionPhase.authorization,
            message = message,
        ),
    )

/** Header that carries the bearer credential. */
private const val AUTHORIZATION_HEADER: String = "authorization"

/** Scheme token written before the credential. */
private const val BEARER_SCHEME: String = "Bearer"

/** Scheme this handler refuses. */
private const val UNSUPPORTED_BEARER_AUTHORIZATION: String = "unsupported_authorization"

/** Credential that is empty. */
private const val UNSAFE_BEARER_HEADER: String = "unsafe_authorization_header"

/** Credential that would split into more than one header field. */
private const val INVALID_BEARER_HEADER_VALUE: String = "invalid_authorization_header_value"

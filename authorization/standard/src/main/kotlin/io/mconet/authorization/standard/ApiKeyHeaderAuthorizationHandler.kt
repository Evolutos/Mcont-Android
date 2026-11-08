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
 * Writes one API-key header onto a new request.
 *
 * [supports] matches only [ApiKeyHeaderAuthorization]. [apply] reads that
 * description's credential once and appends the named header. The input
 * request is not changed. A name that is not a header token, or a credential
 * containing CR or LF, is rejected. The failure text does not include either.
 */
class ApiKeyHeaderAuthorizationHandler : AuthorizationHandler {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "api-key-header-authorization-handler",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns whether [authorization] carries an API-key header name and source.
     */
    override fun supports(authorization: Authorization): Boolean {
        // The class supplies both fields. Another scheme is not inspected further.
        return authorization is ApiKeyHeaderAuthorization
    }

    /**
     * Returns [request] plus the named API-key header.
     *
     * The credential is read only after the header name is accepted. A line
     * break in the credential prevents the new request from being returned.
     */
    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        val described = authorization as? ApiKeyHeaderAuthorization ?: throw unsupportedApiKey()
        if (!acceptedHeaderName(described.headerName)) {
            throw invalidApiKeyHeaderName()
        }
        val value = described.credentialSource.getCredential().expose { it }
        if (containsLineBreak(value)) {
            throw invalidApiKeyHeaderValue()
        }
        return TransportRequest(
            method = request.method,
            url = request.url,
            headers = request.headers + HeaderField.of(described.headerName, value),
            query = request.query,
            body = request.body,
        )
    }
}

/**
 * Returns whether [name] can be stored as one header token.
 *
 * A line break or any other non-token character is rejected. The check does
 * not rewrite the name.
 */
private fun acceptedHeaderName(name: String): Boolean {
    if (containsLineBreak(name)) {
        return false
    }
    return HEADER_TOKEN.matches(name.lowercase())
}

/**
 * Returns whether [value] contains CR or LF.
 */
private fun containsLineBreak(value: String): Boolean = value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0

/**
 * Returns the failure for a scheme this handler does not apply.
 */
private fun unsupportedApiKey(): ModelInteractionException =
    authorizationFailure(
        code = UNSUPPORTED_API_KEY_AUTHORIZATION,
        message = "The API-key handler does not support the supplied authorization.",
    )

/**
 * Returns the failure for a header name that cannot be written.
 */
private fun invalidApiKeyHeaderName(): ModelInteractionException =
    authorizationFailure(
        code = INVALID_API_KEY_HEADER_NAME,
        message = "Authorization header name contains an illegal character.",
    )

/**
 * Returns the failure for a credential that would split the header.
 */
private fun invalidApiKeyHeaderValue(): ModelInteractionException =
    authorizationFailure(
        code = INVALID_API_KEY_HEADER_VALUE,
        message = "Authorization header value contains a line break.",
    )

/**
 * Builds one API-key authorization failure.
 *
 * The message is fixed. No header name or credential is attached.
 */
private fun authorizationFailure(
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

/** Lowercase HTTP token, after the caller’s capitalization is folded. */
private val HEADER_TOKEN: Regex = Regex("^[!#\$%&'*+\\-.^_`|~0-9a-z]+$")

/** Scheme this handler refuses. */
private const val UNSUPPORTED_API_KEY_AUTHORIZATION: String = "unsupported_authorization"

/** Header name that is not one field token. */
private const val INVALID_API_KEY_HEADER_NAME: String = "invalid_authorization_header_name"

/** Credential that would split into more than one header field. */
private const val INVALID_API_KEY_HEADER_VALUE: String = "invalid_authorization_header_value"

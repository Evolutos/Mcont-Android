// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.CancellationException

/**
 * Applies the already selected handler once and keeps the request it returns.
 *
 * The runtime does not read a credential. [handler] receives the assembled
 * request and the merged authorization and returns the request later stages
 * send. The input request is not modified. [CancellationException] is rethrown.
 * A [ModelInteractionException] from the handler is rethrown unchanged, so a
 * handler that already classified a credential failure keeps its code and
 * phase. Any other failure becomes [AUTHORIZATION_FAILED] in the authorization
 * phase, and the thrown message is not copied because it may contain a secret.
 * A returned header name or value that contains NUL, CR, or LF fails with
 * [INVALID_AUTHORIZATION_HEADER_VALUE] and is not copied. Transport is not
 * called.
 *
 * @throws ModelInteractionException when the handler fails or a returned header
 * cannot stay inside one field.
 * @throws CancellationException when the handler or the caller is cancelled.
 */
internal suspend fun applyAuthorization(
    handler: AuthorizationHandler,
    request: TransportRequest,
    authorization: Authorization,
): TransportRequest {
    // The handler owns credential access. This function never calls a credential source.
    val authorized =
        try {
            handler.apply(request, authorization)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (classified: ModelInteractionException) {
            throw classified
        } catch (_: Exception) {
            throw ModelInteractionException(authorizationFailed())
        }
    // A line break or NUL would split one field into another. The text is not retained.
    val headerSplitsAField =
        authorized.headers.any { header ->
            containsFieldBreak(header.name) || containsFieldBreak(header.value)
        }
    if (headerSplitsAField) {
        throw ModelInteractionException(invalidAuthorizationHeader())
    }
    return authorized
}

/**
 * Returns the failure for a handler that did not produce a classified error.
 */
private fun authorizationFailed(): ModelInteractionError {
    // The message is fixed so a secret inside the thrown exception is not stored.
    return ModelInteractionError(
        code = AUTHORIZATION_FAILED,
        category = ErrorCategory.authentication,
        phase = InteractionPhase.authorization,
        message = "Authorization could not be applied.",
    )
}

/**
 * Returns the failure for a header that can inject another field.
 */
private fun invalidAuthorizationHeader(): ModelInteractionError {
    // The rejected name and value stay out of the record.
    return ModelInteractionError(
        code = INVALID_AUTHORIZATION_HEADER_VALUE,
        category = ErrorCategory.authentication,
        phase = InteractionPhase.authorization,
        message = "An authorization header must stay inside one field.",
    )
}

/**
 * Returns whether [text] contains a character that splits a header field.
 */
private fun containsFieldBreak(text: String): Boolean {
    // NUL is rejected here because header construction allows it in a value.
    return text.any { character -> character == '\u0000' || character == '\r' || character == '\n' }
}

/** A handler failure that was not already a model interaction error. */
private const val AUTHORIZATION_FAILED: String = "authorization_failed"

/** A returned header name or value that can inject another field. */
private const val INVALID_AUTHORIZATION_HEADER_VALUE: String = "invalid_authorization_header_value"

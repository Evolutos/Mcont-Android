// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.AuthorizationHandlerResolver
import io.mconet.core.spi.ComponentDescriptor

/**
 * Selects one handler by [AuthorizationHandler.supports].
 *
 * Every handler is asked. Exactly one accepting handler is returned by
 * identity. None fails with [ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND].
 * More than one fails with [ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER].
 * List order is not a ranking. This resolver does not read a credential and
 * does not call [AuthorizationHandler.apply].
 */
class DefaultAuthorizationHandlerResolver : AuthorizationHandlerResolver {
    /**
     * Identity of the built-in handler selector.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "default-authorization-handler-resolver",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns the one handler that accepts [authorization].
     *
     * @throws ModelInteractionException when [handlers] contains no match or
     * more than one match.
     */
    override fun resolve(
        authorization: Authorization,
        handlers: List<AuthorizationHandler>,
    ): AuthorizationHandler {
        // Every candidate is asked. A later candidate can still make the result ambiguous.
        val matches = handlers.filter { handler -> handler.supports(authorization) }
        if (matches.isEmpty()) {
            throw ModelInteractionException(missingHandler().error)
        }
        if (matches.size > 1) {
            throw ModelInteractionException(ambiguousHandlers(matches.size).error)
        }
        return matches.single()
    }
}

/**
 * Returns the failure for an authorization description with no accepting handler.
 *
 * The message does not include the authorization kind.
 */
internal fun missingHandler(): ProcessingResult.Failure {
    // No match is an authentication failure. It is not an ambiguous configuration.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND,
            category = ErrorCategory.authentication,
            phase = InteractionPhase.authorization,
            message = "No authorization handler supports the supplied authorization.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.authorization,
            message = "Authorization requires exactly one compatible handler.",
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Returns the failure for more than one accepting handler.
 *
 * [candidateCount] is the only detail. The message does not name a handler.
 */
internal fun ambiguousHandlers(candidateCount: Int): ProcessingResult.Failure {
    // Several matches stay unresolved. The first match is not chosen.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER,
            category = ErrorCategory.invalidComponentConfiguration,
            phase = InteractionPhase.resolution,
            message = "Multiple authorization handlers support the supplied authorization.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.resolution,
            message = "Authorization requires exactly one compatible handler.",
            details =
                JsonValue.ObjectValue.of(
                    listOf("candidateCount" to JsonValue.NumberValue.of(candidateCount)),
                ),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

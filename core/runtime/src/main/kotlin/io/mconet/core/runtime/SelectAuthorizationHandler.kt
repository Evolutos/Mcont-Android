// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.InteractionExecutionComponents

/**
 * Selects the one handler that accepts [authorization].
 *
 * The resolver and the handler list come from the frozen snapshot. An injected
 * resolver replaces [DefaultAuthorizationHandlerResolver]. This function does
 * not call [AuthorizationHandler.apply] and does not read a credential.
 *
 * @throws ModelInteractionException when no authorization is present, no
 * handler accepts it, or more than one handler accepts it.
 */
internal fun selectAuthorizationHandler(
    components: InteractionExecutionComponents,
    authorization: Authorization?,
): AuthorizationHandler {
    // Access resolution already required an authorization. A missing one cannot select a handler.
    val description =
        authorization
            ?: throw ModelInteractionException(
                ModelInteractionError(
                    code = ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.resolution,
                    message = "Service access resolution requires an absolute endpoint and an authorization.",
                ),
            )
    // The resolver asks every handler. It does not apply the one it returns.
    return components.authorizationHandlerResolver.resolve(description, components.authorizationHandlers)
}

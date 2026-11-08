// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization

/**
 * Selects the one handler that accepts an authorization description.
 *
 * [resolve] returns that handler. It does not apply the description to a
 * request, and it does not define what happens when no handler or several
 * handlers accept the description.
 */
interface AuthorizationHandlerResolver : RuntimeComponent {
    /**
     * Returns the handler for [authorization] from [handlers].
     */
    fun resolve(
        authorization: Authorization,
        handlers: List<AuthorizationHandler>,
    ): AuthorizationHandler
}

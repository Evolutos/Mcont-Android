// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization

/**
 * Applies one authorization description to an encoded request.
 *
 * [supports] reports whether this handler accepts the description.
 * [apply] returns a new request. It does not change the request it received,
 * and it does not choose among handlers.
 */
interface AuthorizationHandler : RuntimeComponent {
    /**
     * Returns whether this handler accepts [authorization].
     */
    fun supports(authorization: Authorization): Boolean

    /**
     * Returns a new request with [authorization] applied to [request].
     */
    suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest
}

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess

/**
 * Resolves layered service access into one result.
 *
 * [resolve] receives the interaction override, the request layer, the client
 * default, and the integration layer. Each argument is null when that layer
 * was omitted. The method returns one access result. It does not read a
 * credential or write the result back into a model request.
 */
interface ServiceAccessResolver : RuntimeComponent {
    /**
     * Returns the access resolved from the four layers.
     *
     * A null argument means that layer did not supply access.
     */
    fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess>
}

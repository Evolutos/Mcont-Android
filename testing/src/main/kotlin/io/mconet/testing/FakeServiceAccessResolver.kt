// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ServiceAccessResolver

/**
 * Access resolver that returns a configured result.
 *
 * [resolve] returns that result for the four layers. The result may be an
 * access value that omits the endpoint and the authorization description.
 * This resolver does not fill those fields and does not read a credential.
 */
class FakeServiceAccessResolver(
    private val result: ProcessingResult<ServiceAccess>,
) : ServiceAccessResolver {
    /**
     * Identity of this test resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "service-access.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the configured access result.
     */
    override fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess> {
        // The configured result is not merged with the layers and is not completed.
        return result
    }
}

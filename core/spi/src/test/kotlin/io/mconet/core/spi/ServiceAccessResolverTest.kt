// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks that an access resolver returns one layer without reading a credential.
 */
class ServiceAccessResolverTest {
    /**
     * Returns the interaction override and leaves the other layers unused.
     */
    @Test
    fun returnsTheOverrideWithoutACredential() {
        val override = ServiceAccess(endpoint = UriValue.absolute("https://api.example/v1"))
        val resolver = OverrideAccessResolver()
        val resolved =
            resolver.resolve(
                serviceAccessOverride = override,
                requestServiceAccess = null,
                defaultServiceAccess = null,
                integrationServiceAccess = null,
            )
        val access = assertIs<ProcessingResult.Success<ServiceAccess>>(resolved).value

        // The override is the result. It has no authorization description and no credential.
        assertSame(override, access)
        assertNull(access.authorization)
    }
}

/**
 * Resolver that returns the interaction override when one was supplied.
 */
private class OverrideAccessResolver : ServiceAccessResolver {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "service-access.override",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess> {
        // The other layers stay unread. No credential source is available here.
        require(requestServiceAccess == null)
        require(defaultServiceAccess == null)
        require(integrationServiceAccess == null)
        return ProcessingResult.Success(requireNotNull(serviceAccessOverride))
    }
}

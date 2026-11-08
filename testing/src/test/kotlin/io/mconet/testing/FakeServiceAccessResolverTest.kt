// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks that an access resolver can return an incomplete access value.
 */
class FakeServiceAccessResolverTest {
    /**
     * Returns an access value that has no endpoint and no authorization.
     */
    @Test
    fun returnsIncompleteAccess() {
        val access = ServiceAccess()
        val resolver = FakeServiceAccessResolver(ProcessingResult.Success(access))
        val resolved = resolver.resolve(null, null, null, null)
        val value = assertIs<ProcessingResult.Success<ServiceAccess>>(resolved).value

        // The missing endpoint and authorization are preserved. No credential was read.
        assertSame(access, value)
        assertNull(value.endpoint)
        assertNull(value.authorization)
    }
}

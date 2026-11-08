// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import io.mconet.core.spi.CredentialSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class BearerAuthorizationTest {
    @Test
    fun storesOnlyTheSourceWithoutReadingTheSecret() {
        val source =
            CredentialSource {
                reads += 1
                SecretValue.of("bearer-secret")
            }
        val authorization = BearerAuthorization(source)
        assertEquals("authorization.bearer", authorization.kind.value)
        assertSame(source, authorization.credentialSource)
        assertEquals(0, reads)
        assertFalse(authorization.toString().contains("bearer-secret"))
    }

    private var reads: Int = 0
}

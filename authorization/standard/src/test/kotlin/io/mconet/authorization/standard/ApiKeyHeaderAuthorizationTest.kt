// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import io.mconet.core.spi.CredentialSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class ApiKeyHeaderAuthorizationTest {
    @Test
    fun storesTheHeaderNameAndSourceWithoutReadingTheSecret() {
        val source =
            CredentialSource {
                reads += 1
                SecretValue.of("key-secret")
            }
        val authorization = ApiKeyHeaderAuthorization(headerName = "X-Api-Key", credentialSource = source)
        assertEquals("authorization.api-key-header", authorization.kind.value)
        assertEquals("X-Api-Key", authorization.headerName)
        assertSame(source, authorization.credentialSource)
        assertEquals(0, reads)
        assertFalse(authorization.toString().contains("key-secret"))
    }

    private var reads: Int = 0
}

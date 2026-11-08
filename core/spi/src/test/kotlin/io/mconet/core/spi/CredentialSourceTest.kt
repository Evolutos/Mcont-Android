// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.SecretValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a credential source returns a secret and nothing else.
 */
class CredentialSourceTest {
    /**
     * Exposes the stored secret only through the secret's own reader.
     */
    @Test
    fun returnsTheSecret() {
        val source = CredentialSource { SecretValue.of("token-value") }
        val secret = runBlocking { source.getCredential() }

        // The caller reads the secret through expose. The source has no request argument.
        assertEquals("token-value", secret.expose { value -> value })
        assertEquals("[REDACTED]", secret.toString())
    }
}

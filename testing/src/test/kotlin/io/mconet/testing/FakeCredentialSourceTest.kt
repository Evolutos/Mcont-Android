// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.SecretValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that credential reads can be counted.
 */
class FakeCredentialSourceTest {
    /**
     * Counts two reads and keeps the secret out of the source text.
     */
    @Test
    fun countsEachRead() {
        val source = FakeCredentialSource(SecretValue.of("token-value"))
        val first = runBlocking { source.getCredential() }
        val second = runBlocking { source.getCredential() }

        // Both reads return the secret. The secret text stays redacted, and the count is two.
        assertEquals("token-value", first.expose { value -> value })
        assertEquals(first, second)
        assertEquals(2, source.reads())
        assertEquals(SecretValue.REDACTED, first.toString())
    }
}

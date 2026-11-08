// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class FixedCredentialTest {
    @Test
    fun eachReadReturnsTheSameSecret() {
        val secret = SecretValue.of("fixed-credential-value")
        val source = fixedCredential(secret)
        val first = runBlocking { source.getCredential() }
        val second = runBlocking { source.getCredential() }
        assertSame(secret, first)
        assertSame(first, second)
        assertEquals("fixed-credential-value", first.expose { it })
        assertFalse(source.toString().contains("fixed-credential-value"))
        assertFalse(first.toString().contains("fixed-credential-value"))
    }
}

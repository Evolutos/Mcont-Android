// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/**
 * Behavioral checks for [SecretValue] redaction and explicit reveal.
 */
class SecretValueTest {
    /**
     * Reveals plaintext only to the consumer supplied by the caller.
     */
    @Test
    fun exposesPlaintextOnlyToTheConsumer() {
        val plaintext = "test-credential"
        val secret = SecretValue.of(plaintext)
        var observed = ""

        // The consumer sees the original text once, and its result is returned.
        val length =
            secret.expose { value ->
                observed = value
                value.length
            }
        assertEquals(plaintext, observed)
        assertEquals(plaintext.length, length)

        // A consumer failure propagates as the same exception.
        val failure = IllegalStateException("consumer failure")
        val thrown =
            assertFailsWith<IllegalStateException> {
                secret.expose {
                    throw failure
                }
            }
        assertSame(failure, thrown)
    }

    /**
     * Keeps plaintext out of equality and every implicit string.
     */
    @Test
    fun redactsImplicitRepresentationsAndDoesNotComparePlaintext() {
        val plaintext = "test-credential"
        val secret = SecretValue.of(plaintext)
        val sameText = SecretValue.of(plaintext)

        // Different instances are not equal, even when the plaintext matches.
        assertNotEquals(secret, sameText)
        assertEquals(secret, secret)

        // Templates and thrown messages use the redacted marker only.
        val rendered = "credential=$secret"
        val failure = IllegalStateException("failed for $secret")
        assertEquals(SecretValue.REDACTED, secret.toString())
        assertEquals("credential=${SecretValue.REDACTED}", rendered)
        assertEquals("failed for ${SecretValue.REDACTED}", failure.message)
        assertFalse(secret.toString().contains(plaintext))
        assertFalse(rendered.contains(plaintext))
        assertFalse(failure.message.orEmpty().contains(plaintext))
    }
}

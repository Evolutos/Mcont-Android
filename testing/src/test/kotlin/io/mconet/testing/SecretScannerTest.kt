// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Checks that plaintext is detected and the redaction marker is allowed.
 */
class SecretScannerTest {
    /**
     * Fails when the carrier contains the plaintext.
     */
    @Test
    fun detectsPlaintext() {
        val failure =
            assertFailsWith<IllegalStateException> {
                SecretScanner.assertAbsent("token-value", "Authorization: Bearer token-value")
            }

        // The failure names the leak and does not repeat the plaintext.
        assertEquals("Secret detected in an inspected carrier.", failure.message)
    }

    /**
     * Allows the redaction marker in place of the plaintext.
     */
    @Test
    fun allowsTheRedactionMarker() {
        // The marker is the public form of a secret. It does not contain the plaintext.
        SecretScanner.assertAbsent("token-value", SecretValue.REDACTED)
        SecretScanner.assertAbsent("token-value", "Authorization failed for [REDACTED]")
    }
}

// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import io.mconet.core.spi.CredentialSource

/**
 * Returns a credential source that yields [secret] on every read.
 *
 * The source retains the wrapper. It does not copy the plaintext, refresh the
 * credential, or expose it through text conversion.
 */
fun fixedCredential(secret: SecretValue): CredentialSource = FixedCredential(secret)

/**
 * Credential source that returns one wrapper captured at construction.
 *
 * [getCredential] returns that same instance. The plaintext is not a field
 * of this source.
 */
private class FixedCredential(
    private val secret: SecretValue,
) : CredentialSource {
    /**
     * Returns the retained credential.
     */
    override suspend fun getCredential(): SecretValue {
        // Repeated reads hand back the same wrapper. They do not allocate another secret.
        return secret
    }

    /**
     * Returns a label that does not contain the credential.
     */
    override fun toString(): String {
        // The label identifies the source. The retained wrapper is not rendered.
        return "fixedCredential"
    }
}

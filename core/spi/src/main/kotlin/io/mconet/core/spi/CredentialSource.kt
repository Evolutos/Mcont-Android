// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.SecretValue

/**
 * Supplies one credential when an authorization handler asks for it.
 *
 * [getCredential] returns the secret. The method does not receive a model
 * request, a target, or an endpoint, so the source cannot choose a credential
 * from those facts.
 */
fun interface CredentialSource {
    /**
     * Returns the credential for this source.
     */
    suspend fun getCredential(): SecretValue
}

// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.SecretValue
import io.mconet.core.spi.CredentialSource

/**
 * Credential source that counts each read.
 *
 * [getCredential] returns the same secret every time and increments the read
 * count. It does not receive a model request, a target, or an endpoint.
 */
class FakeCredentialSource(
    private val secret: SecretValue,
) : CredentialSource {
    private var readCount: Int = 0

    /**
     * Returns how many times [getCredential] has been called.
     */
    fun reads(): Int {
        // The count includes every completed read, including repeated reads of the same secret.
        return readCount
    }

    /**
     * Returns the configured secret and counts the read.
     */
    override suspend fun getCredential(): SecretValue {
        // The count includes this read before the secret is handed back.
        readCount += 1
        return secret
    }
}

// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import io.mconet.core.spi.CredentialSource

/**
 * Returns a credential source that calls [read] on every request.
 *
 * The source stores the reader, not a credential. Each call, including calls
 * that overlap, receives only the secret produced by its own invocation.
 */
fun credentialSource(read: suspend () -> SecretValue): CredentialSource = ReaderCredential(read)

/**
 * Credential source that invokes a reader once per request.
 *
 * The result is returned to that caller. It is not stored for a later or
 * overlapping call.
 */
private class ReaderCredential(
    private val read: suspend () -> SecretValue,
) : CredentialSource {
    /**
     * Reads one credential for this call.
     */
    override suspend fun getCredential(): SecretValue {
        // The local result belongs to this invocation. Another call cannot observe it.
        return read()
    }

    /**
     * Returns a label that does not contain a credential.
     */
    override fun toString(): String {
        // The reader is not rendered, so a captured secret cannot appear here.
        return "credentialSource"
    }
}

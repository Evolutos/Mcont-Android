// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.CredentialSource

/**
 * API key scheme that names a header and a credential source.
 *
 * [headerName] is stored as supplied. [credentialSource] is asked for the
 * secret only when a handler applies this description. The secret itself is
 * not a field. [kind] is `authorization.api-key-header`.
 *
 * @param headerName header that will carry the key.
 * @param credentialSource source that can produce the key.
 */
class ApiKeyHeaderAuthorization(
    val headerName: String,
    val credentialSource: CredentialSource,
) : Authorization {
    /**
     * Scheme identifier for an API key header.
     */
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key-header")
}

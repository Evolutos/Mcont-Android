// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.CredentialSource

/**
 * Bearer scheme that keeps only a credential source.
 *
 * [credentialSource] is asked for the secret only when a handler applies this
 * description. The secret is not a field, and no header name is stored.
 * [kind] is `authorization.bearer`.
 *
 * @param credentialSource source that can produce the bearer token.
 */
class BearerAuthorization(
    val credentialSource: CredentialSource,
) : Authorization {
    /**
     * Scheme identifier for a bearer token.
     */
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.bearer")
}

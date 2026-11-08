// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier

/**
 * Explicit description of a call that uses no credential.
 *
 * [kind] is `authorization.none`. This value is a selected scheme. A missing
 * authorization description stays null at the configuration that omitted it,
 * rather than being replaced by this object. No secret, header, or endpoint
 * is stored.
 */
data object NoAuthorization : Authorization {
    /**
     * Scheme identifier for no credential.
     */
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.none")
}

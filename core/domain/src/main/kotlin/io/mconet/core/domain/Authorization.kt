// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Authorization scheme selected by its kind.
 *
 * The interface carries only the identifier a handler uses to recognize the
 * scheme. It does not store a credential, a header, or an endpoint. A missing
 * authorization description is `null` at the configuration layer that omitted
 * it, not an instance of this interface.
 */
interface Authorization {
    /**
     * Scheme identifier used to select a handler.
     *
     * The identifier is compared exactly, including case.
     */
    val kind: OpenIdentifier
}

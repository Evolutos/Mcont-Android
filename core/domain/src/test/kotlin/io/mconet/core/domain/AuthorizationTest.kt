// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that an [Authorization] description is identified only by its kind.
 */
class AuthorizationTest {
    /**
     * Exposes the scheme identifier supplied by the description.
     */
    @Test
    fun exposesTheSchemeKind() {
        val authorization = FixedKindAuthorization(OpenIdentifier.of("authorization.bearer"))

        // The handler selector is the kind and nothing else is required to implement it.
        assertEquals("authorization.bearer", authorization.kind.value)
        assertEquals(authorization.kind, OpenIdentifier.of("authorization.bearer"))
    }
}

/**
 * Test description that records only a scheme kind.
 *
 * It stands in for a concrete scheme without adding credential storage.
 */
private class FixedKindAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import kotlin.test.Test
import kotlin.test.assertEquals

class NoAuthorizationTest {
    @Test
    fun kindIsAuthorizationNone() {
        assertEquals("authorization.none", NoAuthorization.kind.value)
    }
}

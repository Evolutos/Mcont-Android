// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks that a handler records each apply call.
 */
class FakeAuthorizationHandlerTest {
    /**
     * Records the request and description passed to apply.
     */
    @Test
    fun recordsTheApplyCall() {
        val kind = OpenIdentifier.of("authorization.bearer")
        val handler = FakeAuthorizationHandler(kind)
        val authorization = RecordedAuthorization(kind)
        val request = TransportRequest(method = "POST", url = UriValue.absolute("https://api.example/v1"))
        val applied = runBlocking { handler.apply(request, authorization) }

        // The call is recorded. Another kind is not accepted, and the input request is returned.
        assertTrue(handler.supports(authorization))
        assertFalse(handler.supports(RecordedAuthorization(OpenIdentifier.of("authorization.none"))))
        assertEquals(request, applied)
        assertEquals(listOf(request to authorization), handler.applications())
    }
}

/**
 * Authorization description that stores only its kind.
 */
private class RecordedAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

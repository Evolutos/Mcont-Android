// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.UriValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks that a handler accepts one kind and returns a new request.
 */
class AuthorizationHandlerTest {
    /**
     * Adds a header to a copy and leaves the input request unchanged.
     */
    @Test
    fun returnsANewRequestForASupportedKind() {
        val handler = KindHandler(OpenIdentifier.of("authorization.bearer"))
        val authorization = KindAuthorization(OpenIdentifier.of("authorization.bearer"))
        val request =
            TransportRequest(
                method = "POST",
                url = UriValue.absolute("https://api.example/v1"),
            )
        val applied = runBlocking { handler.apply(request, authorization) }

        // The original request still has no headers. The returned request records the kind.
        assertTrue(handler.supports(authorization))
        assertEquals(emptyList(), request.headers)
        assertEquals(listOf("authorization.bearer"), applied.headers.map { header -> header.value })
        assertFalse(handler.supports(KindAuthorization(OpenIdentifier.of("authorization.none"))))
    }
}

/**
 * Authorization description that stores only its kind.
 */
private class KindAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

/**
 * Handler that accepts one kind and records that kind on a new request.
 */
private class KindHandler(
    private val accepted: OpenIdentifier,
) : AuthorizationHandler {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.fixed",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun supports(authorization: Authorization): Boolean {
        // The kind must match exactly, including case.
        return authorization.kind == accepted
    }

    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // The new request copies the destination and adds one header. The input list is not edited.
        return TransportRequest(
            method = request.method,
            url = request.url,
            headers = request.headers + HeaderField.of("X-Kind", authorization.kind.value),
            query = request.query,
            body = request.body,
        )
    }
}

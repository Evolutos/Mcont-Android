// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.SecretValue
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.CredentialSource
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class NoAuthorizationHandlerTest {
    @Test
    fun applyCopiesTheRequestWithoutReadingACredential() {
        var reads = 0
        val source =
            CredentialSource {
                reads += 1
                SecretValue.of("bearer-secret")
            }
        val handler = NoAuthorizationHandler()
        val request = sampleRequest()
        assertFalse(handler.supports(BearerAuthorization(source)))
        val copied =
            runBlocking {
                handler.apply(request, NoAuthorization)
            }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    handler.apply(request, BearerAuthorization(source))
                }
            }
        assertEquals(0, reads)
        assertNotSame(request, copied)
        assertEquals(request, copied)
        assertSame(request.body, copied.body)
        assertEquals(ErrorCategory.authentication, error.error.category)
        assertEquals(InteractionPhase.authorization, error.error.phase)
        assertEquals("unsupported_authorization", error.error.code)
        assertFalse(error.toString().contains("bearer-secret"))
    }
}

private fun sampleRequest(): TransportRequest =
    TransportRequest(
        method = "POST",
        url = UriValue.absolute("https://models.example/v1"),
        headers = listOf(HeaderField.of("Content-Type", "application/json")),
        query = listOf(QueryField.of("trace", "one")),
        body = ImmutableBytes.copyOf(byteArrayOf(1, 2, 3)),
    )

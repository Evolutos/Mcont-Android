// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.SecretValue
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.CredentialSource
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BearerAuthorizationHandlerTest {
    @Test
    fun applyWritesBearerAndLeavesTheSecretRedacted() {
        var reads = 0
        val secret = SecretValue.of("TEST_ONLY_DO_NOT_USE")
        val source =
            CredentialSource {
                reads += 1
                secret
            }
        val handler = BearerAuthorizationHandler()
        val authorization = BearerAuthorization(source)
        val request =
            TransportRequest(
                method = "POST",
                url = UriValue.absolute("https://models.example/v1"),
                headers = listOf(HeaderField.of("Content-Type", "application/json")),
                body = ImmutableBytes.copyOf(byteArrayOf(1)),
            )
        val applied =
            runBlocking {
                handler.apply(request, authorization)
            }
        assertEquals(true, handler.supports(authorization))
        assertEquals(false, handler.supports(NoAuthorization))
        assertEquals(1, reads)
        assertEquals(
            request.headers + HeaderField.of("authorization", "Bearer TEST_ONLY_DO_NOT_USE"),
            applied.headers,
        )
        assertEquals(SecretValue.REDACTED, secret.toString())
        assertFalse(authorization.toString().contains("TEST_ONLY_DO_NOT_USE"))
    }

    @Test
    fun applyRejectsACredentialThatWouldSplitTheHeader() {
        val handler = BearerAuthorizationHandler()
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    handler.apply(
                        TransportRequest(
                            method = "GET",
                            url = UriValue.absolute("https://models.example/v1"),
                        ),
                        BearerAuthorization(fixedCredential(SecretValue.of("TEST_ONLY_DO_NOT_USE\r\nX-Injected"))),
                    )
                }
            }
        assertEquals("invalid_authorization_header_value", error.error.code)
        assertFalse(error.toString().contains("TEST_ONLY_DO_NOT_USE"))
    }
}

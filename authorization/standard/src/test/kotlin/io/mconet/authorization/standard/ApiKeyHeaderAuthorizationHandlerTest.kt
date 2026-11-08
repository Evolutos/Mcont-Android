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
import kotlin.test.assertSame

class ApiKeyHeaderAuthorizationHandlerTest {
    @Test
    fun applyAppendsTheNamedHeader() {
        var reads = 0
        val source =
            CredentialSource {
                reads += 1
                SecretValue.of("api-key-credential")
            }
        val handler = ApiKeyHeaderAuthorizationHandler()
        val request = sampleRequest()
        val authorization = ApiKeyHeaderAuthorization(headerName = "X-Api-Key", credentialSource = source)
        val applied =
            runBlocking {
                handler.apply(request, authorization)
            }
        assertEquals(true, handler.supports(authorization))
        assertEquals(false, handler.supports(NoAuthorization))
        assertEquals(1, reads)
        assertEquals(request.headers + HeaderField.of("x-api-key", "api-key-credential"), applied.headers)
        assertSame(request.body, applied.body)
        assertEquals(listOf(HeaderField.of("Content-Type", "application/json")), request.headers)
    }

    @Test
    fun applyRejectsALineBreakBeforeWritingTheHeader() {
        var nameReads = 0
        val brokenName =
            CredentialSource {
                nameReads += 1
                SecretValue.of("api-key-credential")
            }
        val brokenValue =
            CredentialSource {
                SecretValue.of("api-key-credential\nX-Injected")
            }
        val handler = ApiKeyHeaderAuthorizationHandler()
        val request = sampleRequest()
        val nameError =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    handler.apply(
                        request,
                        ApiKeyHeaderAuthorization(headerName = "x-api-key\rset", credentialSource = brokenName),
                    )
                }
            }
        val valueError =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    handler.apply(
                        request,
                        ApiKeyHeaderAuthorization(headerName = "x-api-key", credentialSource = brokenValue),
                    )
                }
            }
        assertEquals(0, nameReads)
        assertEquals("invalid_authorization_header_name", nameError.error.code)
        assertEquals("invalid_authorization_header_value", valueError.error.code)
        assertFalse(nameError.toString().contains("api-key-credential"))
        assertFalse(valueError.toString().contains("api-key-credential"))
        assertEquals(request.headers, sampleRequest().headers)
    }
}

private fun sampleRequest(): TransportRequest =
    TransportRequest(
        method = "POST",
        url = UriValue.absolute("https://models.example/v1"),
        headers = listOf(HeaderField.of("Content-Type", "application/json")),
        body = ImmutableBytes.copyOf(byteArrayOf(1, 2, 3)),
    )

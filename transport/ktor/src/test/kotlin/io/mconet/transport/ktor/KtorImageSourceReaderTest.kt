// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class KtorImageSourceReaderTest {
    @Test
    fun readFollowsARedirectWithoutModelHeaders() {
        val engine =
            MockEngine { request ->
                if (request.url.encodedPath == "/img") {
                    respond(
                        content = byteArrayOf(1, 2),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "image/png; charset=binary"),
                    )
                } else {
                    respond(
                        content = "",
                        status = HttpStatusCode.Found,
                        headers = headersOf(HttpHeaders.Location, "https://images.example/img"),
                    )
                }
            }
        val reader = KtorImageSourceReader(engine)
        val image =
            runBlocking {
                reader.read("https://images.example/start", 32)
            }
        assertEquals(2, engine.requestHistory.size)
        engine.requestHistory.forEach { request ->
            assertEquals("GET", request.method.value)
            assertFalse(request.headers.contains(HttpHeaders.Authorization))
            assertFalse(request.headers.contains(HttpHeaders.Cookie))
        }
        assertEquals(listOf(1.toByte(), 2.toByte()), image.bytes.toByteArray().toList())
        assertEquals("image/png; charset=binary", image.contentType)
        assertEquals("https://images.example/img", image.finalUri)
        engine.close()
    }

    @Test
    fun readDoesNotRequestARedirectThatCarriesUserinfo() {
        val engine =
            MockEngine {
                respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://user:secret-pass@images.example/img"),
                )
            }
        val reader = KtorImageSourceReader(engine)
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    reader.read("https://images.example/start", 32)
                }
            }
        assertEquals(1, engine.requestHistory.size)
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, error.error.code)
        assertEquals(ErrorCategory.invalidRequest, error.error.category)
        assertEquals(InteractionPhase.transport, error.error.phase)
        assertEquals("Image URI must be http(s) without userinfo.", error.error.message)
        assertFalse(error.toString().contains("secret-pass"))
        engine.close()
    }
}

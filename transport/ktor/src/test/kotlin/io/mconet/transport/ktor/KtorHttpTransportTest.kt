// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class KtorHttpTransportTest {
    @Test
    fun sendMapsSuccessAndServiceErrorWithoutParsingTheBody() {
        val requests = mutableListOf<HttpRequestData>()
        val engine =
            MockEngine { request ->
                requests += request
                val status =
                    if (request.url.parameters["kind"] == "fail") {
                        HttpStatusCode.InternalServerError
                    } else {
                        HttpStatusCode.Created
                    }
                respond(
                    content = byteArrayOf(1, 2),
                    status = status,
                    headers = headersOf("X-Trace", "kept"),
                )
            }
        val transport = KtorHttpTransport(engine)
        val context = TransportContext(deadline = null, maxResponseBodyBytes = 64)
        val success =
            runBlocking {
                transport.send(sampleRequest(kind = "ok"), context)
            }
        val failure =
            runBlocking {
                transport.send(sampleRequest(kind = "fail"), context)
            }
        assertEquals(TransportOutcome.success, success.metadata.outcome)
        assertEquals(201, success.metadata.statusCode)
        assertEquals(listOf(1.toByte(), 2.toByte()), success.body.toByteArray().toList())
        assertEquals(listOf(HeaderField.of("x-trace", "kept")), success.metadata.headers)
        assertEquals(TransportOutcome.serviceError, failure.metadata.outcome)
        assertEquals(500, failure.metadata.statusCode)
        assertEquals(listOf(1.toByte(), 2.toByte()), failure.body.toByteArray().toList())
        val observed = requests.first()
        assertEquals("POST", observed.method.value)
        assertEquals("https://models.example/v1", observed.url.toString().substringBefore('?'))
        assertEquals(listOf("ok"), observed.url.parameters.getAll("kind"))
        assertEquals("marked", observed.headers["x-kind"])
        val body = assertIs<OutgoingContent.ByteArrayContent>(observed.body)
        assertEquals(listOf(9.toByte()), body.bytes().toList())
        engine.close()
    }

    @Test
    fun sendLeavesARedirectOnTheOriginalCall() {
        val engine =
            MockEngine { request ->
                if (request.url.encodedPath == "/next") {
                    respond("followed", HttpStatusCode.OK)
                } else {
                    respond(
                        content = "stay",
                        status = HttpStatusCode.Found,
                        headers = headersOf(HttpHeaders.Location, "https://models.example/next"),
                    )
                }
            }
        val transport = KtorHttpTransport(engine)
        val response =
            runBlocking {
                transport.send(
                    TransportRequest(
                        method = "GET",
                        url = UriValue.absolute("https://models.example/v1"),
                    ),
                    TransportContext(deadline = null, maxResponseBodyBytes = 32),
                )
            }
        assertEquals(1, engine.requestHistory.size)
        assertEquals(TransportOutcome.serviceError, response.metadata.outcome)
        assertEquals(302, response.metadata.statusCode)
        assertEquals("stay", response.body.toByteArray().decodeToString())
        engine.close()
    }
}

private fun sampleRequest(kind: String): TransportRequest =
    TransportRequest(
        method = "POST",
        url = UriValue.absolute("https://models.example/v1"),
        headers = listOf(HeaderField.of("X-Kind", "marked")),
        query = listOf(QueryField.of("kind", kind)),
        body = ImmutableBytes.copyOf(byteArrayOf(9)),
    )

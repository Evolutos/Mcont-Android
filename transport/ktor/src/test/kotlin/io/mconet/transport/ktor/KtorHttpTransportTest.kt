// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.engine.cio.CIOEngineConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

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

    @Test
    fun sendCancelsWhenTheBodyPassesTheContextCeiling() {
        val engine =
            MockEngine { request ->
                val content =
                    if (request.url.parameters["fit"] == "exact") {
                        byteArrayOf(1, 2, 3, 4)
                    } else {
                        byteArrayOf(1, 2, 3, 4, 5)
                    }
                respond(
                    content = content,
                    status = HttpStatusCode.OK,
                    headers = headersOf("X-Secret", "TEST_ONLY_DO_NOT_USE"),
                )
            }
        val transport = KtorHttpTransport(engine)
        val exact =
            runBlocking {
                transport.send(
                    TransportRequest(
                        method = "GET",
                        url = UriValue.absolute("https://models.example/v1"),
                        query = listOf(QueryField.of("fit", "exact")),
                    ),
                    TransportContext(deadline = null, maxResponseBodyBytes = 4),
                )
            }
        assertEquals(listOf(1.toByte(), 2.toByte(), 3.toByte(), 4.toByte()), exact.body.toByteArray().toList())
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    transport.send(
                        TransportRequest(
                            method = "GET",
                            url = UriValue.absolute("https://models.example/v1"),
                        ),
                        TransportContext(deadline = null, maxResponseBodyBytes = 4),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE, error.error.code)
        assertEquals(ErrorCategory.invalidRequest, error.error.category)
        assertEquals(InteractionPhase.transport, error.error.phase)
        assertEquals("Response body exceeds its byte limit.", error.error.message)
        assertEquals(null, error.error.cause)
        assertFalse(error.toString().contains("TEST_ONLY_DO_NOT_USE"))
        engine.close()
    }

    @Test
    fun openReturnsChannelFramesWithoutOneCompleteArray() {
        val payload = ByteArray(FRAME_BOUNDARY) { index -> (index % 251).toByte() }
        val engine =
            MockEngine {
                respond(
                    content = payload,
                    status = HttpStatusCode.OK,
                    headers = headersOf("X-Trace", "kept"),
                )
            }
        val transport = KtorHttpTransport(engine)
        val opened =
            runBlocking {
                transport.open(
                    TransportRequest(
                        method = "GET",
                        url = UriValue.absolute("https://models.example/v1"),
                    ),
                    TransportContext(deadline = null, maxResponseBodyBytes = 20_000),
                )
            }
        assertEquals(TransportOutcome.success, opened.metadata.outcome)
        assertEquals(200, opened.metadata.statusCode)
        assertEquals(listOf(HeaderField.of("x-trace", "kept")), opened.metadata.headers)
        val frames = runBlocking { opened.body.toList() }
        assertEquals(2, frames.size)
        assertEquals(8_192, frames[0].toByteArray().size)
        assertEquals(1, frames[1].toByteArray().size)
        assertEquals(payload.toList(), frames.flatMap { it.toByteArray().toList() })
        engine.close()
    }

    @Test
    fun engineKeepsTheFixedTimeouts() {
        val config = CIOEngineConfig()
        applyModelTimeouts(config)
        assertEquals(10_000L, config.endpoint.connectTimeout)
        assertEquals(120_000L, config.requestTimeout)
        assertEquals(60_000L, config.endpoint.socketTimeout)
        assertEquals(CONNECT_TIMEOUT_MILLIS, config.endpoint.connectTimeout)
        assertEquals(REQUEST_TIMEOUT_MILLIS, config.requestTimeout)
        assertEquals(SOCKET_TIMEOUT_MILLIS, config.endpoint.socketTimeout)
    }

    @Test
    fun sendLetsAnEarlierDeadlineReplaceTheFixedTimeout() {
        val seen = mutableListOf<Long?>()
        val engine =
            MockEngine { request ->
                val timeout = request.getCapabilityOrNull(HttpTimeoutCapability)
                seen += timeout?.connectTimeoutMillis
                seen += timeout?.requestTimeoutMillis
                seen += timeout?.socketTimeoutMillis
                respond("ok", HttpStatusCode.OK)
            }
        val transport = KtorHttpTransport(engine)
        runBlocking {
            transport.send(sampleRequest(kind = "ok"), TransportContext(deadline = null, maxResponseBodyBytes = 32))
            transport.send(
                sampleRequest(kind = "ok"),
                TransportContext(deadline = Clock.System.now().plus(5.seconds), maxResponseBodyBytes = 32),
            )
            transport.send(
                sampleRequest(kind = "ok"),
                TransportContext(deadline = Clock.System.now().minus(1.seconds), maxResponseBodyBytes = 32),
            )
        }
        assertEquals(listOf(10_000L, 120_000L, 60_000L), seen.take(3))
        seen.drop(3).take(3).forEach { timeout ->
            assertTrue(checkNotNull(timeout) in 1_000L..5_000L)
        }
        assertEquals(listOf(1L, 1L, 1L), seen.drop(6))
        engine.close()
    }

    @Test
    fun closeLeavesASuppliedEngineOpen() {
        val engine =
            MockEngine {
                respond("ok", HttpStatusCode.OK)
            }
        val transport = KtorHttpTransport(engine)
        transport.close()
        transport.close()
        assertFailsWith<IllegalStateException> {
            runBlocking {
                transport.send(sampleRequest(kind = "ok"), TransportContext(deadline = null, maxResponseBodyBytes = 16))
            }
        }
        val replacement = KtorHttpTransport(engine)
        val response =
            runBlocking {
                replacement.send(
                    sampleRequest(kind = "ok"),
                    TransportContext(deadline = null, maxResponseBodyBytes = 16),
                )
            }
        assertEquals(200, response.metadata.statusCode)
        replacement.close()
        engine.close()
    }
}

private const val FRAME_BOUNDARY: Int = 8193

private fun sampleRequest(kind: String): TransportRequest =
    TransportRequest(
        method = "POST",
        url = UriValue.absolute("https://models.example/v1"),
        headers = listOf(HeaderField.of("X-Kind", "marked")),
        query = listOf(QueryField.of("kind", kind)),
        body = ImmutableBytes.copyOf(byteArrayOf(9)),
    )

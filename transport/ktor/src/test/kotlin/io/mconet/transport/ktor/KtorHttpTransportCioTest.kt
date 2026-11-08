// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.text.Charsets

class KtorHttpTransportCioTest {
    @Test
    fun cioEngineReceivesALocalResponse() {
        val server = ServerSocket(0)
        val worker =
            Thread {
                server.accept().use { socket ->
                    val seen = ByteArrayOutputStream()
                    val input = socket.getInputStream()
                    while (!seen.toString(Charsets.US_ASCII.name()).contains("\r\n\r\n")) {
                        val next = input.read()
                        if (next < 0) {
                            break
                        }
                        seen.write(next)
                    }
                    val payload =
                        "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                    socket.getOutputStream().write(payload.toByteArray(Charsets.US_ASCII))
                    socket.getOutputStream().flush()
                }
            }
        worker.start()
        val transport = KtorHttpTransport()
        try {
            val response =
                runBlocking {
                    transport.send(
                        TransportRequest(
                            method = "GET",
                            url = UriValue.absolute("http://127.0.0.1:${server.localPort}/"),
                        ),
                        TransportContext(deadline = null, maxResponseBodyBytes = 64),
                    )
                }
            assertEquals(TransportOutcome.success, response.metadata.outcome)
            assertEquals(200, response.metadata.statusCode)
            assertEquals("ok", response.body.toByteArray().decodeToString())
        } finally {
            transport.close()
            server.close()
            worker.join(2_000)
        }
    }
}

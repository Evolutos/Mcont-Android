// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a transport returns a response for one request and context.
 */
class TransportTest {
    /**
     * Returns the request body as the response body.
     */
    @Test
    fun returnsTheResponseForTheRequest() {
        val transport = EchoTransport()
        val request =
            TransportRequest(
                method = "POST",
                url = UriValue.absolute("https://api.example/v1"),
                body = ImmutableBytes.copyOf(byteArrayOf(7)),
            )
        val response = runBlocking { transport.send(request, TransportContext(null, 32L)) }

        // The body comes back as bytes. The context ceiling is not written into the metadata.
        assertEquals(TransportOutcome.success, response.metadata.outcome)
        assertEquals(listOf<Byte>(7), response.body.toByteArray().toList())
    }
}

/**
 * Transport that echoes the request body.
 */
private class EchoTransport : Transport {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "transport.echo",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        // The response body is the encoded request body. The ceiling stays on the context.
        return TransportResponse(
            TransportResponseMetadata(TransportOutcome.success, 200),
            request.body,
        )
    }
}

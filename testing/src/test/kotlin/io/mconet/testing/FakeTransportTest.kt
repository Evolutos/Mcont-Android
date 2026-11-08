// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.StreamingByteTransport
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Checks a scripted send and an optional framed open.
 */
class FakeTransportTest {
    /**
     * Records the send context and does not expose a stream open.
     */
    @Test
    fun sendsWithTheCallContext() {
        val response =
            TransportResponse(
                metadata = TransportResponseMetadata(TransportOutcome.success, 200),
                body = ImmutableBytes.copyOf(byteArrayOf(7)),
            )
        val transport =
            FakeTransport { _, _ ->
                // The scripted response is the whole send result.
                response
            }
        val request = request()
        val context = TransportContext(deadline = null, maxResponseBodyBytes = 64L)
        val sent = runBlocking { transport.send(request, context) }

        // The recorded context is the one passed to send. This transport cannot open a stream.
        assertEquals(response, sent)
        assertEquals(listOf(request to context), transport.sendCalls())
        assertEquals(emptyList(), transport.openCalls())
        assertFalse(transport is StreamingByteTransport)
    }

    /**
     * Records the open context and returns the scripted frames.
     */
    @Test
    fun opensWithTheCallContext() {
        val frames = StreamingTransportResponse(TransportResponseMetadata(TransportOutcome.success, 200), flowOf())
        val transport =
            FakeTransport.opening(
                onSend = { _, _ ->
                    // Send remains available on a transport that can also open.
                    error("This test does not send.")
                },
                onOpen = { _, _ ->
                    // The scripted frames are the whole open result.
                    frames
                },
            )
        val request = request()
        val context = TransportContext(deadline = null, maxResponseBodyBytes = 128L)
        val opened = runBlocking { assertIs<StreamingByteTransport>(transport).open(request, context) }

        // The recorded context is the one passed to open. Send was not called.
        assertEquals(frames, opened)
        assertEquals(listOf(request to context), transport.openCalls())
        assertEquals(emptyList(), transport.sendCalls())
        assertTrue(transport is StreamingByteTransport)
    }
}

/**
 * Returns one encoded request for the transport fake.
 */
private fun request(): TransportRequest {
    // The method and URL identify the call. The body stays empty.
    return TransportRequest(method = "POST", url = UriValue.absolute("https://api.example/v1"))
}

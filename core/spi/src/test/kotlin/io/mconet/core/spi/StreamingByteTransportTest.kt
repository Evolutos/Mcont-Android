// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that opening a request returns metadata and frames.
 */
class StreamingByteTransportTest {
    /**
     * Returns one frame for the opened request.
     */
    @Test
    fun returnsMetadataAndFrames() {
        val transport = OneFrameTransport()
        val request =
            TransportRequest(
                method = "POST",
                url = UriValue.absolute("https://api.example/v1"),
                body = ImmutableBytes.copyOf(byteArrayOf(1)),
            )
        val response = runBlocking { transport.open(request, TransportContext(null, 64L)) }
        val frames = runBlocking { response.body.toList() }

        // Metadata is present before the frame is collected.
        assertEquals(TransportOutcome.success, response.metadata.outcome)
        assertEquals(listOf(listOf<Byte>(1)), frames.map { frame -> frame.toByteArray().toList() })
    }
}

/**
 * Transport that returns the request body as one frame.
 */
private class OneFrameTransport : StreamingByteTransport {
    override suspend fun open(
        request: TransportRequest,
        context: TransportContext,
    ): StreamingTransportResponse {
        // The frame is the encoded body. The ceiling stays on the context.
        return StreamingTransportResponse(
            TransportResponseMetadata(TransportOutcome.success, 200),
            flowOf(request.body),
        )
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Opens one request and returns its response as frames.
 *
 * [open] uses the same request and call limits as a complete send. The returned
 * response carries metadata and a frame flow. This interface does not identify
 * a component and does not decode the frames.
 */
interface StreamingByteTransport {
    /**
     * Returns the framed response for [request] under [context].
     */
    suspend fun open(
        request: TransportRequest,
        context: TransportContext,
    ): StreamingTransportResponse
}

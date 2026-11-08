// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Sends one encoded request and returns the complete response.
 *
 * [send] receives the request and the call limits. It does not choose an
 * adapter, decode the body, or read a credential. The interface has no default
 * implementation.
 */
interface Transport : RuntimeComponent {
    /**
     * Returns the response for [request] under [context].
     */
    suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse
}

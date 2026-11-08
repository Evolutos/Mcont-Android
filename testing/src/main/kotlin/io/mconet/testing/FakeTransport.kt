// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.StreamingByteTransport
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse

/**
 * Script that produces a complete response for one send.
 */
private typealias SendScript = suspend (TransportRequest, TransportContext) -> TransportResponse

/**
 * Script that produces frames for one open.
 */
private typealias OpenScript = suspend (TransportRequest, TransportContext) -> StreamingTransportResponse

/**
 * Transport that returns a scripted response and can optionally open a stream.
 *
 * [send] always accepts the encoded request and the call limits. [invoke]
 * creates a transport that only sends. [opening] creates one that also opens
 * a frame stream. A send-only transport is not a [StreamingByteTransport].
 * Neither operation reads a credential or decodes a body.
 */
sealed class FakeTransport private constructor(
    private val onSend: SendScript,
) : Transport {
    private val sendRecords = mutableListOf<Pair<TransportRequest, TransportContext>>()
    private val openRecords = mutableListOf<Pair<TransportRequest, TransportContext>>()

    /**
     * Identity of this test transport.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "transport.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the scripted response and records [request] and [context].
     */
    final override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        // The record keeps the call limits with the request before the scripted response is returned.
        sendRecords += request to context
        return onSend(request, context)
    }

    /**
     * Returns the send calls in order.
     *
     * The list is a copy of the record.
     */
    fun sendCalls(): List<Pair<TransportRequest, TransportContext>> {
        // A caller can inspect the copy without changing the record.
        return sendRecords.toList()
    }

    /**
     * Returns the open calls in order.
     *
     * A send-only transport keeps this empty. The list is a copy of the record.
     */
    fun openCalls(): List<Pair<TransportRequest, TransportContext>> {
        // Opening is recorded only by a transport created with an opener.
        return openRecords.toList()
    }

    /**
     * Records one open call.
     *
     * The request and the call limits stay together.
     */
    protected fun recordOpen(
        request: TransportRequest,
        context: TransportContext,
    ) {
        // The record is the same shape as a send call, but it is kept separate.
        openRecords += request to context
    }

    /**
     * Builds a send-only transport or one that also opens a stream.
     */
    companion object {
        /**
         * Returns a transport whose [onSend] handles [send].
         *
         * The result does not open a stream.
         */
        operator fun invoke(onSend: SendScript): FakeTransport {
            // No opener is stored, so the result is not a streaming transport.
            return SendOnlyTransport(onSend)
        }

        /**
         * Returns a transport that sends with [onSend] and opens with [onOpen].
         *
         * Both operations receive the request and the call limits.
         */
        fun opening(
            onSend: SendScript,
            onOpen: OpenScript,
        ): FakeTransport {
            // The result is a streaming transport because an opener was supplied.
            return OpeningTransport(onSend, onOpen)
        }
    }

    /**
     * Transport that records send calls and does not open a stream.
     */
    private class SendOnlyTransport(
        onSend: SendScript,
    ) : FakeTransport(onSend)

    /**
     * Transport that records send calls and opens a scripted frame stream.
     */
    private class OpeningTransport(
        onSend: SendScript,
        private val onOpen: OpenScript,
    ) : FakeTransport(onSend),
        StreamingByteTransport {
        /**
         * Returns the scripted frames and records [request] and [context].
         */
        override suspend fun open(
            request: TransportRequest,
            context: TransportContext,
        ): StreamingTransportResponse {
            // The call limits are recorded before the scripted frames are returned.
            recordOpen(request, context)
            return onOpen(request, context)
        }
    }
}

// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpMethod
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readBuffer
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.StreamingByteTransport
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.readByteArray

/**
 * HTTP transport that sends one model request through a Ktor client.
 *
 * The client is created from [engine] with redirects disabled. A 3xx response
 * stays on this call so the body and headers are not sent to another URL.
 * Statuses map onto a transport outcome. The body bytes are returned unchanged.
 * This type does not parse an error body and it does not select an authorization
 * handler.
 *
 * @param engine engine that performs the call.
 */
class KtorHttpTransport(
    engine: HttpClientEngine,
) : Transport,
    StreamingByteTransport {
    private val httpClient: HttpClient =
        HttpClient(engine) {
            // Model calls must not follow a 3xx response.
            followRedirects = false
        }

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "ktor-http-transport",
            version = "1.0.0",
            capabilities = setOf(OpenIdentifier.of("transport.http")),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Sends [request] and returns the status, headers, and body.
     *
     * A 2xx status is [TransportOutcome.success]. Any other status from 100
     * through 599 is [TransportOutcome.serviceError]. The body is returned in
     * either case and is not interpreted. Reading stops at
     * [TransportContext.maxResponseBodyBytes]. A body past that ceiling cancels
     * the call and throws [ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE].
     * [TransportContext.deadline] is not applied on this path.
     */
    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        val response = execute(request)
        return TransportResponse(
            metadata = responseMetadata(response),
            body = readBoundedBody(response, context.maxResponseBodyBytes),
        )
    }

    /**
     * Opens [request] and returns its body as frames.
     *
     * Metadata is available before the body is collected. Each frame is one
     * read from the response channel, limited to [FRAME_BYTES] and to the
     * bytes still allowed by [TransportContext.maxResponseBodyBytes]. Frames
     * are not joined into one array. A further unread byte past the ceiling
     * cancels the call with [ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE].
     */
    override suspend fun open(
        request: TransportRequest,
        context: TransportContext,
    ): StreamingTransportResponse {
        val response = execute(request)
        val channel = response.bodyAsChannel()
        return StreamingTransportResponse(
            metadata = responseMetadata(response),
            body = frames(response, channel, context.maxResponseBodyBytes),
        )
    }

    /**
     * Emits channel reads without assembling them.
     *
     * A read stops at the frame size or at the remaining ceiling, whichever
     * is smaller. Bytes beyond the ceiling are not emitted.
     */
    private fun frames(
        response: HttpResponse,
        channel: ByteReadChannel,
        maxBytes: Long,
    ): Flow<ImmutableBytes> =
        flow {
            var accepted = 0L
            while (!channel.exhausted()) {
                val room = maxBytes - accepted
                val bytes = channel.readBuffer(minOf(room, FRAME_BYTES.toLong())).readByteArray()
                if (bytes.isEmpty()) {
                    break
                }
                accepted += bytes.size.toLong()
                emit(ImmutableBytes.copyOf(bytes))
                if (accepted == maxBytes && !channel.exhausted()) {
                    throw cancelOversizedBody(response, channel)
                }
            }
        }

    /**
     * Reads [response] until [maxBytes], then stops.
     *
     * Bytes up to the ceiling are kept. The next unread byte means the body
     * does not fit: that remainder is not copied, the call is cancelled, and
     * the failure carries no byte count, header, or body text.
     */
    private suspend fun readBoundedBody(
        response: HttpResponse,
        maxBytes: Long,
    ): ImmutableBytes {
        val channel = response.bodyAsChannel()
        val accepted = channel.readBuffer(maxBytes)
        if (!channel.exhausted()) {
            throw cancelOversizedBody(response, channel)
        }
        return ImmutableBytes.copyOf(accepted.readByteArray())
    }

    /**
     * Performs one HTTP call for [request].
     *
     * Method, headers, query occurrences, and body bytes are copied onto the
     * call. Header names are already lowercase tokens. Query names stay in
     * their original case. The body is not logged.
     */
    private suspend fun execute(request: TransportRequest): HttpResponse =
        httpClient.request(request.url.value) {
            method = HttpMethod(request.method)
            request.headers.forEach { header ->
                headers.append(header.name, header.value)
            }
            request.query.forEach { field ->
                url.parameters.append(field.name, field.value)
            }
            setBody(request.body.toByteArray())
        }
}

/**
 * Cancels [response] after [channel] still has unread bytes.
 *
 * The thrown failure is the body-limit error. Cancelling the call stops any
 * further socket read. The error text does not include the ceiling or the body.
 */
private fun cancelOversizedBody(
    response: HttpResponse,
    channel: ByteReadChannel,
): ModelInteractionException {
    val failure = responseBodyTooLarge()
    channel.cancel(failure)
    response.call.cancel(CancellationException(failure.message))
    return failure
}

/**
 * Returns the body-limit failure.
 *
 * The message, category, and phase are fixed. No received byte is attached.
 */
private fun responseBodyTooLarge(): ModelInteractionException =
    ModelInteractionException(
        ModelInteractionError(
            code = ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE,
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.transport,
            message = "Response body exceeds its byte limit.",
        ),
    )

/**
 * Maps an HTTP status to a transport outcome.
 *
 * Statuses from 200 through 299 are success. Every other status from 100
 * through 599 is a service error, including redirect statuses. A status
 * outside that range is a transport error because no HTTP response category
 * applies.
 */
private fun outcomeForStatus(status: Int): TransportOutcome =
    when (status) {
        in HTTP_SUCCESS_START..HTTP_SUCCESS_END -> TransportOutcome.success
        in HTTP_STATUS_START..HTTP_STATUS_END -> TransportOutcome.serviceError
        else -> TransportOutcome.transportError
    }

/**
 * Copies the status and headers from [response].
 *
 * The outcome follows the status. The body is not part of this value.
 */
private fun responseMetadata(response: HttpResponse): TransportResponseMetadata =
    TransportResponseMetadata(
        outcome = outcomeForStatus(response.status.value),
        statusCode = response.status.value,
        headers = headerFields(response),
    )

/**
 * Copies response headers without combining repeated names.
 *
 * Each value stays a separate field. Names are stored as header tokens.
 */
private fun headerFields(response: HttpResponse): List<HeaderField> {
    val fields = mutableListOf<HeaderField>()
    response.headers.forEach { name, values ->
        values.forEach { value ->
            fields += HeaderField.of(name, value)
        }
    }
    return fields
}

/** Largest body slice returned as one frame. */
private const val FRAME_BYTES: Int = 8192

/** First success status. */
private const val HTTP_SUCCESS_START: Int = 200

/** Last success status. */
private const val HTTP_SUCCESS_END: Int = 299

/** First HTTP status this transport classifies. */
private const val HTTP_STATUS_START: Int = 100

/** Last HTTP status this transport classifies. */
private const val HTTP_STATUS_END: Int = 599

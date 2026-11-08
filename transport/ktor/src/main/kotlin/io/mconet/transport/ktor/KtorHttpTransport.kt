// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.CIOEngineConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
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
import kotlin.time.Clock
import kotlin.time.Instant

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
 * @param manageEngine whether closing this transport also closes [engine].
 */
class KtorHttpTransport internal constructor(
    private val engine: HttpClientEngine,
    manageEngine: Boolean,
) : Transport,
    StreamingByteTransport {
    /**
     * Creates a transport that uses [engine] and leaves it open on [close].
     */
    constructor(engine: HttpClientEngine) : this(engine, manageEngine = false)

    /**
     * Creates a transport on the CIO engine with the fixed timeouts.
     *
     * [close] also closes that engine.
     */
    constructor() : this(modelEngine(), manageEngine = true)

    private val httpClient: HttpClient =
        HttpClient(if (manageEngine) engine else SharedEngine(engine)) {
            // Model calls must not follow a 3xx response.
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
                socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
            }
        }

    /**
     * Closes the client created for this transport.
     *
     * A second call has no further effect. An engine supplied by the caller
     * stays open. The engine created by the no-arg constructor is closed
     * with this client.
     */
    fun close() {
        httpClient.close()
    }

    /**
     * Returns an engine view for an image reader that shares [engine].
     *
     * Closing the view does not close [engine]. [close] still closes it when
     * this transport created the engine.
     */
    internal fun imageEngine(): HttpClientEngine {
        // The image client must not close the model engine a second time.
        return SharedEngine(engine)
    }

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "ktor-http-transport",
            version = "1.0.0",
            capabilities =
                setOf(
                    OpenIdentifier.of("transport.http"),
                    // A chat stream plan requires this capability from one selected component.
                    OpenIdentifier.of("server_stream"),
                ),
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
     * A deadline earlier than a fixed timeout replaces that timeout.
     */
    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        val response = execute(request, context.deadline)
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
        val response = execute(request, context.deadline)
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
    private suspend fun execute(
        request: TransportRequest,
        deadline: Instant?,
    ): HttpResponse =
        httpClient.request(request.url.value) {
            method = HttpMethod(request.method)
            request.headers.forEach { header ->
                headers.append(header.name, header.value)
            }
            request.query.forEach { field ->
                url.parameters.append(field.name, field.value)
            }
            setBody(request.body.toByteArray())
            applyCallTimeout(deadline)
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

/**
 * Engine view whose [close] does not close the caller's engine.
 *
 * The client still stops its own resources. A shared engine stays usable.
 */
private class SharedEngine(
    private val delegate: HttpClientEngine,
) : HttpClientEngine by delegate {
    override fun close() {
        // The caller closes the shared engine. This view only stops the client.
    }
}

/** Largest body slice returned as one frame. */
private const val FRAME_BYTES: Int = 8192

/** Time allowed to establish a connection. */
internal const val CONNECT_TIMEOUT_MILLIS: Long = 10_000L

/** Time allowed for one complete request. */
internal const val REQUEST_TIMEOUT_MILLIS: Long = 120_000L

/** Time allowed for a socket read or write. */
internal const val SOCKET_TIMEOUT_MILLIS: Long = 60_000L

/**
 * Shortest finite timeout used when the deadline has already passed.
 *
 * A zero timeout means no timeout, so an elapsed deadline still has to name a
 * positive duration.
 */
private const val ELAPSED_DEADLINE_TIMEOUT_MILLIS: Long = 1L

/**
 * Creates the CIO engine used for model calls.
 *
 * Connect, request, and socket limits are the fixed engine timeouts. A call
 * can still use a shorter deadline through the request timeout.
 */
internal fun modelEngine(): HttpClientEngine =
    CIO.create {
        applyModelTimeouts(this)
    }

/**
 * Writes the fixed connect, request, and socket timeouts onto [config].
 *
 * These are the engine defaults. A call deadline can still select a shorter
 * request timeout later.
 */
internal fun applyModelTimeouts(config: CIOEngineConfig) {
    config.requestTimeout = REQUEST_TIMEOUT_MILLIS
    config.endpoint.connectTimeout = CONNECT_TIMEOUT_MILLIS
    config.endpoint.socketTimeout = SOCKET_TIMEOUT_MILLIS
}

/**
 * Applies the fixed timeouts, then lets an earlier deadline replace each one.
 *
 * The three limits are chosen separately. A deadline that has already passed
 * leaves only the shortest finite timeout.
 */
private fun HttpRequestBuilder.applyCallTimeout(deadline: Instant?) {
    timeout {
        connectTimeoutMillis = allowedMillis(CONNECT_TIMEOUT_MILLIS, deadline)
        requestTimeoutMillis = allowedMillis(REQUEST_TIMEOUT_MILLIS, deadline)
        socketTimeoutMillis = allowedMillis(SOCKET_TIMEOUT_MILLIS, deadline)
    }
}

/**
 * Returns the timeout that should govern this call.
 *
 * A missing deadline keeps [fixed]. A future deadline keeps the smaller of
 * [fixed] and the remaining time. An elapsed deadline does not become zero.
 */
private fun allowedMillis(
    fixed: Long,
    deadline: Instant?,
): Long {
    val remaining = deadline?.let { (it - Clock.System.now()).inWholeMilliseconds }
    val limited =
        when {
            remaining == null -> fixed
            remaining <= 0L -> ELAPSED_DEADLINE_TIMEOUT_MILLIS
            else -> minOf(fixed, remaining)
        }
    return limited
}

/** First success status. */
private const val HTTP_SUCCESS_START: Int = 200

/** Last success status. */
private const val HTTP_SUCCESS_END: Int = 299

/** First HTTP status this transport classifies. */
private const val HTTP_STATUS_START: Int = 100

/** Last HTTP status this transport classifies. */
private const val HTTP_STATUS_END: Int = 599

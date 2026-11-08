// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpMethod
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata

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
) : Transport {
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
     * either case and is not interpreted. [context] must already carry a
     * positive byte ceiling. This path does not stop the read at that ceiling
     * and does not apply [TransportContext.deadline].
     */
    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        // The ceiling is required, but this path does not stop the read at it.
        require(context.maxResponseBodyBytes > 0L)
        val response = execute(request)
        return TransportResponse(
            metadata =
                TransportResponseMetadata(
                    outcome = outcomeForStatus(response.status.value),
                    statusCode = response.status.value,
                    headers = headerFields(response),
                ),
            body = ImmutableBytes.copyOf(response.bodyAsBytes()),
        )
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

/** First success status. */
private const val HTTP_SUCCESS_START: Int = 200

/** Last success status. */
private const val HTTP_SUCCESS_END: Int = 299

/** First HTTP status this transport classifies. */
private const val HTTP_STATUS_START: Int = 100

/** Last HTTP status this transport classifies. */
private const val HTTP_STATUS_END: Int = 599

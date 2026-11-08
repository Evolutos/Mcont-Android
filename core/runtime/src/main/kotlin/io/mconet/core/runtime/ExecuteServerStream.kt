// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.StreamingByteTransport
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.TransportContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

/**
 * Opens one server stream and assembles the model output.
 *
 * A transport that implements [StreamingByteTransport] is opened. Any other
 * transport is sent once and its body becomes one frame. [CancellationException]
 * and a [ModelInteractionException] are rethrown. Any other open or send
 * failure becomes [ModelInteractionErrorCodes.TRANSPORT_FAILED] in the network
 * category, and the thrown text is not copied. [TransportOutcome.serviceError]
 * collects frames up to the streaming error ceiling, then uses the error
 * decoder fixed before send and [io.mconet.core.spi.TaskProtocolAdapter.parseError].
 * Any other outcome that is not success fails with
 * [ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME]. Success calls the
 * selected reader and does not change the returned type id, does not use the
 * success decoder, and does not check the content type. [parseResponse] and
 * the request target then produce the output.
 *
 * @throws ModelInteractionException when the stream cannot be opened, the error
 * body is too large, or the response cannot be parsed.
 * @throws CancellationException when the caller or the transport is cancelled.
 */
internal suspend fun executeServerStream(prepared: PreparedInteraction): ModelOutput {
    // The authorized request is opened or sent. The pre-authorization copy is not used.
    val opened = openServerStream(prepared)
    if (opened.metadata.outcome == TransportOutcome.serviceError) {
        throw streamServiceError(prepared, opened)
    }
    if (opened.metadata.outcome != TransportOutcome.success) {
        throw ModelInteractionException(unexpectedStreamOutcome())
    }
    return readStreamSuccess(prepared, opened)
}

/**
 * Opens the authorized request, or sends it once when the transport has no frames.
 */
private suspend fun openServerStream(prepared: PreparedInteraction): StreamingTransportResponse {
    // The context carries the same deadline and response ceiling as a unary send.
    val context = TransportContext(prepared.deadline, prepared.maxResponseBodyBytes)
    val request = prepared.authorizedTransportRequest
    try {
        val streaming = prepared.transport as? StreamingByteTransport
        if (streaming != null) {
            return streaming.open(request, context)
        }
        val response = prepared.transport.send(request, context)
        return StreamingTransportResponse(response.metadata, singleFrame(response.body))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (classified: ModelInteractionException) {
        throw classified
    } catch (_: Exception) {
        throw ModelInteractionException(streamTransportFailed())
    }
}

/**
 * Returns one frame for a complete body, or an empty flow when the body is empty.
 */
private fun singleFrame(body: ImmutableBytes): Flow<ImmutableBytes> {
    // An empty send has no frame. A non-empty body is not split.
    return flow {
        if (body.size > 0) {
            emit(body)
        }
    }
}

/**
 * Decodes a streaming service error after collecting at most the error ceiling.
 */
private suspend fun streamServiceError(
    prepared: PreparedInteraction,
    opened: StreamingTransportResponse,
): Nothing {
    // The success decoder is not used. Frames past the error ceiling are not decoded.
    val body = collectErrorBody(opened.body, prepared.maxStreamingErrorBodyBytes)
    val decoded = withoutUnclassifiedFailure { prepared.errorPayloadDecoder.decode(body) }
    throw ModelInteractionException(
        prepared.taskProtocolAdapter.parseError(decoded, opened.metadata),
    )
}

/**
 * Returns the frames joined into one body, or fails when they pass [maxBytes].
 */
private suspend fun collectErrorBody(
    frames: Flow<ImmutableBytes>,
    maxBytes: Long,
): ImmutableBytes {
    // The running total stops the collect before another decoder sees the bytes.
    val chunks = mutableListOf<ByteArray>()
    var total = 0L
    frames.collect { frame ->
        val next = total + frame.size.toLong()
        if (next > maxBytes) {
            throw ModelInteractionException(bodyTooLarge())
        }
        chunks += frame.toByteArray()
        total = next
    }
    val combined = ByteArray(total.toInt())
    var offset = 0
    for (chunk in chunks) {
        chunk.copyInto(combined, offset)
        offset += chunk.size
    }
    return ImmutableBytes.copyOf(combined)
}

/**
 * Reads a successful stream without the success decoder or a content-type check.
 */
private suspend fun readStreamSuccess(
    prepared: PreparedInteraction,
    opened: StreamingTransportResponse,
): ModelOutput {
    // The reader was required before the adapter. Its type id is passed through.
    val reader = prepared.serverStreamReader ?: throw ModelInteractionException(missingServerStreamReader())
    val payload =
        withoutUnclassifiedFailure {
            reader.read(
                opened.body,
                prepared.maxResponseBodyBytes,
                prepared.maxFrameBytes,
            ) {
                // Text pieces belong to the reader. The assembled output comes from parseResponse.
            }
        }
    val parsed =
        when (val result = prepared.taskProtocolAdapter.parseResponse(payload, opened.metadata)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(result.error)
            is ProcessingResult.Success -> result.value
        }
    return assembleModelOutput(prepared, parsed)
}

/**
 * Returns the failure for an open or send that produced no response.
 */
private fun streamTransportFailed(): ModelInteractionError {
    // The thrown text is omitted because it can contain request details.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.TRANSPORT_FAILED,
        category = ErrorCategory.network,
        phase = InteractionPhase.transport,
        message = "The transport did not return a response.",
    )
}

/**
 * Returns the failure for a stream outcome other than success or service error.
 */
private fun unexpectedStreamOutcome(): ModelInteractionError {
    // The outcome text is not copied. The reader does not run for this failure.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME,
        category = ErrorCategory.modelService,
        phase = InteractionPhase.transport,
        message = "The transport outcome was not a successful response.",
    )
}

/**
 * Returns the failure for a streaming error body past its ceiling.
 */
private fun bodyTooLarge(): ModelInteractionError {
    // The frame bytes are not stored with the failure.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.transport,
        message = "Response body exceeds its byte limit.",
    )
}

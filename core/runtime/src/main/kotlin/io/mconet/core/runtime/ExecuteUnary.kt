// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.matchesPlannedMediaType
import io.mconet.core.domain.outputStatusForFinishReason
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportResponse
import kotlinx.coroutines.CancellationException

/**
 * Sends one unary request and assembles the model output.
 *
 * The transport receives the authorized request and the call deadline and
 * response-body ceiling. A failure that is not already a model interaction
 * error becomes [ModelInteractionErrorCodes.TRANSPORT_FAILED], and the thrown
 * text is not copied. [TransportOutcome.serviceError] uses the error decoder
 * fixed before send and [io.mconet.core.spi.TaskProtocolAdapter.parseError].
 * [TransportOutcome.success] compares the response content type with the
 * validated plan through [matchesPlannedMediaType], then uses the success
 * decoder fixed before send and [io.mconet.core.spi.TaskProtocolAdapter.parseResponse].
 * Any other outcome fails with [ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME].
 * The output target is the request target. This function does not call a codec.
 *
 * @throws ModelInteractionException when the send, media type, decode, or parse fails.
 * @throws CancellationException when the caller or the transport is cancelled.
 */
internal suspend fun executeUnary(prepared: PreparedInteraction): ModelOutput {
    // The authorized request is the one the handler returned. The pre-authorization copy is not sent.
    val response =
        try {
            prepared.transport.send(
                prepared.authorizedTransportRequest,
                TransportContext(prepared.deadline, prepared.maxResponseBodyBytes),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (classified: ModelInteractionException) {
            throw classified
        } catch (_: Exception) {
            throw ModelInteractionException(transportFailed())
        }
    // A service error is a body. It is not treated as a successful task result.
    if (response.metadata.outcome == TransportOutcome.serviceError) {
        throw serviceError(prepared, response)
    }
    if (response.metadata.outcome != TransportOutcome.success) {
        throw ModelInteractionException(unexpectedOutcome())
    }
    return readSuccess(prepared, response)
}

/**
 * Decodes a service-error body with the error decoder fixed before send.
 */
private suspend fun serviceError(
    prepared: PreparedInteraction,
    response: TransportResponse,
): Nothing {
    // The success decoder is not used, and the content type does not choose another decoder.
    val decoded = withoutUnclassifiedFailure { prepared.errorPayloadDecoder.decode(response.body) }
    throw ModelInteractionException(
        prepared.taskProtocolAdapter.parseError(decoded, response.metadata),
    )
}

/**
 * Checks the planned media type, then decodes and parses a success body.
 */
private suspend fun readSuccess(
    prepared: PreparedInteraction,
    response: TransportResponse,
): ModelOutput {
    // The first content-type header is the response type. A parameter such as charset stays on it.
    val headers = response.metadata.headers
    val contentTypeHeader = headers.firstOrNull { header -> header.name == CONTENT_TYPE }
    val mediaType = contentTypeHeader?.value
    val plan = prepared.executionPlan
    if (mediaType == null || !matchesPlannedMediaType(mediaType, plan.primaryMediaType, plan.structuredSuffix)) {
        throw ModelInteractionException(contentTypeMismatch())
    }
    // The decoder was selected before send. A mismatch above does not select a different one.
    val decoded = withoutUnclassifiedFailure { prepared.successPayloadDecoder.decode(response.body) }
    val parsed =
        when (val result = prepared.taskProtocolAdapter.parseResponse(decoded, response.metadata)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(result.error)
            is ProcessingResult.Success -> result.value
        }
    return assembleModelOutput(prepared, parsed)
}

/**
 * Copies the parsed facts onto the request target.
 */
internal fun assembleModelOutput(
    prepared: PreparedInteraction,
    parsed: ParsedTaskResponse,
): ModelOutput {
    // A missing finish reason does not invent one. The request target is not replaced.
    val status = parsed.finishReason?.let(::outputStatusForFinishReason) ?: OutputStatus.unknown
    return ModelOutput(
        target = prepared.request.target,
        status = status,
        text = parsed.text,
        finishReason = parsed.finishReason,
        usage = parsed.usage,
        artifacts = parsed.artifacts,
        assistantToolTurns = parsed.assistantToolTurns,
    )
}

/**
 * Returns the failure for a transport that did not produce a response.
 */
private fun transportFailed(): ModelInteractionError {
    // The thrown transport message is omitted because it can contain request details.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.TRANSPORT_FAILED,
        category = ErrorCategory.network,
        phase = InteractionPhase.transport,
        message = "The transport could not complete the request.",
    )
}

/**
 * Returns the failure for an outcome other than success or service error.
 */
private fun unexpectedOutcome(): ModelInteractionError {
    // The outcome text is not copied. Decoding does not run for this failure.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME,
        category = ErrorCategory.modelService,
        phase = InteractionPhase.transport,
        message = "The transport outcome was not a successful response.",
    )
}

/**
 * Returns the failure for a success body whose content type misses the plan.
 */
private fun contentTypeMismatch(): ModelInteractionError {
    // The header text is not stored. The selected decoder is not replaced.
    return ModelInteractionError(
        code = CONTENT_TYPE_MISMATCH,
        category = ErrorCategory.protocol,
        phase = InteractionPhase.decoding,
        message = "The response content type does not match the plan.",
    )
}

/** Header that carries the response media type. */
private const val CONTENT_TYPE: String = "content-type"

/** A success response whose content type is outside the validated plan. */
private const val CONTENT_TYPE_MISMATCH: String = "content_type_mismatch"

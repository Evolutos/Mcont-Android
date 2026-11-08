// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException

/**
 * Throws the failure used when the raw frames pass the body ceiling.
 *
 * The message does not include the ceiling or any frame bytes.
 */
internal fun streamBodyTooLarge(): Nothing =
    streamFailure(
        ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE,
        ErrorCategory.invalidRequest,
        InteractionPhase.transport,
        "Response body exceeds its byte limit.",
    )

/**
 * Throws the failure used when one data line passes the frame ceiling.
 *
 * The message does not include the line or the ceiling.
 */
internal fun streamFrameTooLarge(): Nothing =
    streamFailure(
        ModelInteractionErrorCodes.STREAMING_FRAME_TOO_LARGE,
        ErrorCategory.invalidRequest,
        InteractionPhase.decoding,
        "A streaming event exceeds the frame byte limit.",
    )

/**
 * Throws the failure used when the stream text cannot be read.
 *
 * Malformed UTF-8 and a data line that is not a JSON object use this failure.
 * The message does not include the text.
 */
internal fun streamInvalidPayload(): Nothing =
    streamFailure(
        ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
        ErrorCategory.deserialization,
        InteractionPhase.decoding,
        "The streaming response could not be read.",
    )

/**
 * Throws the failure used when an event object carries an error object.
 */
internal fun streamServiceError(): Nothing =
    streamFailure(
        ModelInteractionErrorCodes.STREAM_SERVICE_ERROR,
        ErrorCategory.modelService,
        InteractionPhase.responseParsing,
        "The service returned an error while streaming.",
    )

/**
 * Throws [error] as the interaction exception the reader surfaces.
 */
private fun streamFailure(
    code: String,
    category: ErrorCategory,
    phase: InteractionPhase,
    message: String,
): Nothing =
    throw ModelInteractionException(
        ModelInteractionError(
            code = code,
            category = category,
            phase = phase,
            message = message,
        ),
    )

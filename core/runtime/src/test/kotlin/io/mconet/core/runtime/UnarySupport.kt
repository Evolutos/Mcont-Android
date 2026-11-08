// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeTransport

/**
 * Returns an adapter whose plan media type is application/custom.
 */
internal fun unaryAdapter(
    parsed: ParsedTaskResponse,
    failure: ModelInteractionError = unaryServiceFailure(),
    responseFailure: ModelInteractionError? = null,
): UnaryAdapter {
    // The ports match the recording decoders. The suffix is absent, so the type must match exactly.
    return UnaryAdapter(
        plan =
            ProtocolExecutionPlan(
                method = "POST",
                path = "/v1/custom",
                primaryMediaType = "application/custom",
                structuredSuffix = null,
                requestTypeId = OpenIdentifier.of("protocol.request"),
                successTypeId = OpenIdentifier.of("protocol.response"),
                errorTypeId = OpenIdentifier.of("protocol.error"),
                capabilities = emptySet(),
                bodySigningMode = "none",
            ),
        parsed = parsed,
        failure = failure,
        responseFailure = responseFailure,
    )
}

/**
 * Returns the success decoder fixed before send.
 */
internal fun unarySuccessDecoder(): RecordingDecoder {
    // The returned type id is how a test recognizes this decoder's output.
    return RecordingDecoder(
        OpenIdentifier.of("protocol.response"),
        OpenIdentifier.of("protocol.response"),
    )
}

/**
 * Returns the error decoder fixed before send.
 */
internal fun unaryErrorDecoder(): RecordingDecoder {
    // The returned type id is distinct from the success decoder.
    return RecordingDecoder(
        OpenIdentifier.of("protocol.error"),
        OpenIdentifier.of("protocol.error"),
    )
}

/**
 * Returns a classified service failure.
 */
internal fun unaryServiceFailure(): ModelInteractionError {
    // The message is fixed so a test can recognize this error instance.
    return ModelInteractionError(
        code = "service_authentication_failed",
        category = ErrorCategory.authentication,
        phase = InteractionPhase.authorization,
        message = "The credential was rejected.",
    )
}

/**
 * Returns a transport whose scripted response uses [outcome], [mediaType], and [body].
 */
internal fun unaryResponse(
    outcome: TransportOutcome,
    mediaType: String,
    body: ImmutableBytes,
): FakeTransport {
    // The caller inspects the authorized request after send returns.
    return FakeTransport { _, _ ->
        TransportResponse(
            TransportResponseMetadata(
                outcome,
                200,
                listOf(HeaderField.of("content-type", mediaType)),
            ),
            body,
        )
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput

/**
 * Stops a server stream before the unary send.
 *
 * Opening the stream is a separate branch. This function does not call
 * [io.mconet.core.spi.Transport.send] and does not decode a body.
 *
 * @throws ModelInteractionException always, until the streaming branch opens the call.
 */
internal suspend fun executeServerStream(prepared: PreparedInteraction): ModelOutput {
    // Unary send must not run. Opening the stream replaces this stop.
    check(prepared.mode == InteractionMode.serverStream) { "Only a server stream reaches this branch." }
    throw ModelInteractionException(serverStreamNotOpened())
}

/**
 * Returns the failure used while the streaming branch is not open.
 */
private fun serverStreamNotOpened(): ModelInteractionError {
    // No response was received, so this is not a decoded service payload.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME,
        category = ErrorCategory.modelService,
        phase = InteractionPhase.transport,
        message = "A server stream is not sent as one response.",
    )
}

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException

/**
 * Rejects every body-signing mode other than [SUPPORTED_BODY_SIGNING_MODE].
 *
 * The comparison is exact. A different case, surrounding space, or an empty
 * mode fails. The rejected text is not copied into the error, because a signing
 * mode can carry key material. This function does not call
 * [io.mconet.core.spi.AuthorizationHandler.apply] and does not read a credential.
 *
 * @throws ModelInteractionException with [ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING]
 * when [bodySigningMode] is not `none`.
 */
internal fun requireSupportedBodySigningMode(bodySigningMode: String) {
    // R1 signs nothing. Any other token stops before a handler can be applied.
    if (bodySigningMode == SUPPORTED_BODY_SIGNING_MODE) {
        return
    }
    throw ModelInteractionException(unsupportedBodySigning())
}

/**
 * Returns the failure for a body-signing mode this release does not implement.
 *
 * The message does not repeat the rejected mode.
 */
private fun unsupportedBodySigning(): ModelInteractionError {
    // Authorization is the stage that refuses to sign. The mode stays out of the text.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING,
        category = ErrorCategory.unsupportedFeature,
        phase = InteractionPhase.authorization,
        message = "Body signing is not supported.",
    )
}

/** The only body-signing mode the runtime accepts before authorization is applied. */
private const val SUPPORTED_BODY_SIGNING_MODE: String = "none"

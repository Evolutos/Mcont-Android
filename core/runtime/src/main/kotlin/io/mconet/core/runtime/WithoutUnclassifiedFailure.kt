// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import kotlinx.coroutines.CancellationException

/**
 * Runs [block] and keeps an unclassified failure from carrying its own message.
 *
 * [CancellationException] and [ModelInteractionException] are rethrown. Any
 * other exception becomes [DECODING_FAILED]. The original message is not
 * copied, because a decoder or reader can include response text.
 */
internal suspend fun <T> withoutUnclassifiedFailure(block: suspend () -> T): T {
    try {
        return block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (classified: ModelInteractionException) {
        throw classified
    } catch (_: Exception) {
        throw ModelInteractionException(decodingFailed())
    }
}

/**
 * Returns the failure for a decoder or reader that threw an unclassified exception.
 */
private fun decodingFailed(): ModelInteractionError {
    // The thrown text is omitted. No cause is attached.
    return ModelInteractionError(
        code = DECODING_FAILED,
        category = ErrorCategory.deserialization,
        phase = InteractionPhase.decoding,
        message = "The response could not be decoded.",
    )
}

/** A decoder or reader failure that was not already classified. */
private const val DECODING_FAILED: String = "decoding_failed"

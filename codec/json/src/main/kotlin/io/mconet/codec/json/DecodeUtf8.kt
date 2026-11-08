// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ProcessingResult
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Decodes one complete body as strict UTF-8.
 *
 * [decodeUtf8] accepts only well-formed UTF-8. A malformed or truncated
 * sequence becomes a deserialization failure. The failure does not include
 * the body or the coding exception. An empty body is an empty string.
 */
fun decodeUtf8(bytes: ImmutableBytes): ProcessingResult<String> {
    // REPORT makes the decoder fail instead of inserting a replacement character.
    val decoder =
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    return try {
        // The copy is the complete body. Decoding stops at the end of that copy.
        val text = decoder.decode(ByteBuffer.wrap(bytes.toByteArray()))
        ProcessingResult.Success(text.toString())
    } catch (_: CharacterCodingException) {
        // The coding exception can describe the input. It is not attached or quoted.
        ProcessingResult.Failure(invalidUtf8())
    }
}

/**
 * Returns the failure used for a body that is not strict UTF-8.
 */
private fun invalidUtf8(): ModelInteractionError {
    // The message is fixed so the original bytes cannot appear in it.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.DESERIALIZATION,
        category = ErrorCategory.deserialization,
        phase = InteractionPhase.decoding,
        message = "The body is not strict UTF-8.",
    )
}

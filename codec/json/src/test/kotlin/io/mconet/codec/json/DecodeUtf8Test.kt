// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ProcessingResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Checks strict UTF-8 decoding of a complete body.
 */
class DecodeUtf8Test {
    /**
     * Decodes a well-formed body, including an empty one.
     */
    @Test
    fun decodesWellFormedUtf8() {
        val text = assertIs<ProcessingResult.Success<String>>(decodeUtf8(ImmutableBytes.EMPTY)).value
        val word =
            assertIs<ProcessingResult.Success<String>>(
                decodeUtf8(ImmutableBytes.copyOf(byteArrayOf(0x61, 0xC3.toByte(), 0xA9.toByte()))),
            ).value

        // Empty bytes are an empty string. The two-byte sequence is the character é.
        assertEquals("", text)
        assertEquals("aé", word)
    }

    /**
     * Rejects a malformed sequence without quoting it.
     */
    @Test
    fun rejectsMalformedUtf8() {
        val failure =
            assertIs<ProcessingResult.Failure>(
                decodeUtf8(ImmutableBytes.copyOf(byteArrayOf(0xFF.toByte()))),
            )

        // The record names the failure and does not carry the coding exception or the byte.
        assertEquals(ModelInteractionErrorCodes.DESERIALIZATION, failure.error.code)
        assertEquals(ErrorCategory.deserialization, failure.error.category)
        assertEquals(InteractionPhase.decoding, failure.error.phase)
        assertEquals("The body is not strict UTF-8.", failure.error.message)
        assertNull(failure.error.cause)
    }
}

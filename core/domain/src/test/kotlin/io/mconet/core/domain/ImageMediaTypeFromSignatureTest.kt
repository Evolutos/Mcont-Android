// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks recognition of the four image signatures.
 */
class ImageMediaTypeFromSignatureTest {
    /**
     * Recognizes PNG, JPEG, GIF, and WebP headers.
     */
    @Test
    fun recognizesTheFourImageSignatures() {
        assertEquals("image/png", imageMediaTypeFromSignature(header(0x89, 0x50, 0x4E, 0x47, 0x0D)))
        assertEquals("image/jpeg", imageMediaTypeFromSignature(header(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals("image/gif", imageMediaTypeFromSignature(header(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)))
        assertEquals(
            "image/webp",
            imageMediaTypeFromSignature(
                header(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50),
            ),
        )
    }

    /**
     * Returns null for a short header, a RIFF container that is not WebP, and other bytes.
     */
    @Test
    fun returnsNullWhenTheSignatureIsNotAKnownImage() {
        assertNull(imageMediaTypeFromSignature(ImmutableBytes.EMPTY))
        assertNull(imageMediaTypeFromSignature(header(0x89, 0x50, 0x4E)))
        assertNull(imageMediaTypeFromSignature(header(0xFF, 0xD8, 0x00)))
        assertNull(
            imageMediaTypeFromSignature(
                header(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x41, 0x56, 0x45),
            ),
        )
        assertNull(imageMediaTypeFromSignature(header(0x3C, 0x73, 0x76, 0x67)))
    }
}

/**
 * Returns a snapshot of [values] interpreted as unsigned header bytes.
 */
private fun header(vararg values: Int): ImmutableBytes {
    // The integer literals are the unsigned signature bytes used by the image formats.
    val bytes = ByteArray(values.size) { index -> values[index].toByte() }
    return ImmutableBytes.copyOf(bytes)
}

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks image bytes, the raw content type, and the final URL.
 */
class ImageSourceResponseTest {
    /**
     * Keeps a missing content type and the final URL.
     */
    @Test
    fun keepsBytesWithoutAContentType() {
        val source = byteArrayOf(1, 2)
        val response =
            ImageSourceResponse(
                bytes = ImmutableBytes.copyOf(source),
                contentType = null,
                finalUri = "https://cdn.example/photo.png",
            )
        source[0] = 9

        // The stored bytes stay independent of the input array, and no media type is inferred.
        assertEquals(listOf<Byte>(1, 2), response.bytes.toByteArray().toList())
        assertNull(response.contentType)
        assertEquals("https://cdn.example/photo.png", response.finalUri)
    }

    /**
     * Stores the Content-Type text without trimming or rewriting it.
     */
    @Test
    fun keepsTheRawContentType() {
        val response =
            ImageSourceResponse(
                bytes = ImmutableBytes.EMPTY,
                contentType = " image/png; charset=binary ",
                finalUri = " https://cdn.example/final ",
            )

        // Parameters and spaces remain part of the reported type and URL.
        assertEquals(" image/png; charset=binary ", response.contentType)
        assertEquals(" https://cdn.example/final ", response.finalUri)
    }
}

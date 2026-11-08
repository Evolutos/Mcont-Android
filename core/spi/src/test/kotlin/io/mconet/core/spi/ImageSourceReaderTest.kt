// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that an image reader returns source bytes without naming a signature.
 */
class ImageSourceReaderTest {
    /**
     * Returns the supplied bytes and the final URL.
     */
    @Test
    fun returnsTheSourceBytesAndFinalUrl() {
        val reader =
            ImageSourceReader { uri, maxBytes ->
                // The response repeats the URI and records the ceiling. No signature is inspected.
                ImageSourceResponse(
                    bytes = ImmutableBytes.copyOf(byteArrayOf(maxBytes.toByte())),
                    contentType = null,
                    finalUri = uri,
                )
            }
        val response = runBlocking { reader.read("https://cdn.example/a.png", 20L) }

        // The content type stays absent. The bytes are not turned into a media type.
        assertNull(response.contentType)
        assertEquals("https://cdn.example/a.png", response.finalUri)
        assertEquals(listOf<Byte>(20), response.bytes.toByteArray().toList())
    }
}

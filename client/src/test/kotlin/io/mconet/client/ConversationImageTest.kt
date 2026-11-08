// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ImmutableBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks that a convenience image keeps exactly one source.
 */
class ConversationImageTest {
    /**
     * Stores inline bytes with their media type and no URI.
     */
    @Test
    fun storesBytesWithoutAUri() {
        val bytes = ImmutableBytes.copyOf(byteArrayOf(1, 2, 3))
        val image = ConversationImage(mediaType = "image/png", bytes = bytes)

        // The media type is not parsed. The other source stays absent.
        assertEquals("image/png", image.mediaType)
        assertEquals(bytes, image.bytes)
        assertNull(image.uri)
        assertEquals(image, ConversationImage(mediaType = "image/png", bytes = bytes))
    }

    /**
     * Stores a URI and keeps a missing media type missing.
     */
    @Test
    fun storesAUriWithoutBytes() {
        val image = ConversationImage(uri = " https://images.example/a.png ")

        // Surrounding spaces stay. Bytes are not invented from the URI.
        assertEquals(" https://images.example/a.png ", image.uri)
        assertNull(image.mediaType)
        assertNull(image.bytes)
    }

    /**
     * Rejects both sources and inline bytes that have no media type.
     */
    @Test
    fun rejectsTwoSourcesOrBytesWithoutAMediaType() {
        val bytes = ImmutableBytes.copyOf(byteArrayOf(1))
        val both =
            assertFailsWith<IllegalArgumentException> {
                ConversationImage(mediaType = "image/png", bytes = bytes, uri = "https://images.example/a.png")
            }
        val neither =
            assertFailsWith<IllegalArgumentException> {
                ConversationImage()
            }
        val missingType =
            assertFailsWith<IllegalArgumentException> {
                ConversationImage(bytes = bytes)
            }

        // The failure names the rule and does not include the URI.
        assertEquals("An image needs bytes or a uri, and not both.", both.message)
        assertEquals("An image needs bytes or a uri, and not both.", neither.message)
        assertEquals("Inline image bytes need a media type.", missingType.message)
        assertEquals(false, both.message!!.contains("images.example"))
    }
}

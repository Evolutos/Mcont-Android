// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/**
 * Checks that inline bytes and a URI stay separate image sources.
 */
class ImageArtifactTest {
    /**
     * Stores inline bytes and the media type supplied with them.
     */
    @Test
    fun storesInlineBytesApartFromAUri() {
        val source = byteArrayOf(1, 2, 3)
        val inline =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.photo"),
                bytes = ImmutableBytes.copyOf(source),
                mediaType = " image/png ",
            )
        source[0] = 9

        // The media type is not trimmed, and the stored bytes stay independent of the input array.
        assertEquals(" image/png ", inline.mediaType)
        assertEquals(listOf<Byte>(1, 2, 3), inline.bytes.toByteArray().toList())
        assertEquals(
            inline,
            ImageArtifact.Inline(
                OpenIdentifier.of("artifact.photo"),
                ImmutableBytes.copyOf(byteArrayOf(1, 2, 3)),
                " image/png ",
            ),
        )
    }

    /**
     * Stores an HTTP URI and a data URI without reading either one.
     */
    @Test
    fun storesAUriWithoutReadingIt() {
        val remote =
            ImageArtifact.Uri(
                OpenIdentifier.of("artifact.remote"),
                UriValue.absolute("https://cdn.example/photo.png"),
            )
        val embedded =
            ImageArtifact.Uri(
                OpenIdentifier.of("artifact.embedded"),
                UriValue.absolute("data:image/png;base64,AAAA"),
            )

        // Both are URI sources. The data payload remains part of the URI text.
        assertIs<ImageArtifact.Uri>(remote)
        assertEquals("https://cdn.example/photo.png", remote.uri.value)
        assertEquals("data:image/png;base64,AAAA", embedded.uri.value)
        assertNotEquals<ImageArtifact>(remote, embedded)
    }
}

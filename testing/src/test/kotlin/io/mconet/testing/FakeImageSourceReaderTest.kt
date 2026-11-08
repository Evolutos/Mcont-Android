// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.spi.ImageSourceResponse
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that an image reader records the URI and ceiling only.
 */
class FakeImageSourceReaderTest {
    /**
     * Returns the scripted source without a header field.
     */
    @Test
    fun readsTheUriAndCeilingOnly() {
        val response =
            ImageSourceResponse(
                bytes = ImmutableBytes.copyOf(byteArrayOf(1, 2)),
                contentType = " image/png; charset=binary ",
                finalUri = "https://cdn.example/final.png",
            )
        val reader =
            FakeImageSourceReader { uri, maxBytes ->
                // The script can see only the URI and the ceiling.
                assertEquals("https://cdn.example/photo.png", uri)
                assertEquals(20L, maxBytes)
                response
            }
        val read = runBlocking { reader.read("https://cdn.example/photo.png", 20L) }

        // The recorded call has those two facts. The content type stays raw.
        assertEquals(response, read)
        assertEquals(listOf("https://cdn.example/photo.png" to 20L), reader.reads())
        assertEquals(" image/png; charset=binary ", read.contentType)
    }
}

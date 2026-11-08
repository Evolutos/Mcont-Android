// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.TransportOutcome
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that response metadata and body stay separate.
 */
class TransportResponseTest {
    /**
     * Stores the status on the metadata and the bytes on the body.
     */
    @Test
    fun storesMetadataApartFromTheBody() {
        val response =
            TransportResponse(
                metadata = TransportResponseMetadata(TransportOutcome.success, 200),
                body = ImmutableBytes.copyOf(byteArrayOf(4, 5)),
            )

        // The status is not derived from the bytes, and the bytes are not stored in the metadata.
        assertEquals(200, response.metadata.statusCode)
        assertEquals(listOf<Byte>(4, 5), response.body.toByteArray().toList())
        assertEquals(0, response.metadata.headers.size)
    }
}

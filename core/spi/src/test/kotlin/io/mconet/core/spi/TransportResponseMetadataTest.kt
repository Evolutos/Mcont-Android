// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.TransportOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks that outcome, numeric status, and headers stay separate.
 */
class TransportResponseMetadataTest {
    /**
     * Stores an outcome without inventing a status or a header.
     */
    @Test
    fun storesAnOutcomeWithoutStatusOrHeaders() {
        val metadata = TransportResponseMetadata(TransportOutcome.transportError)

        // The failure outcome does not become a numeric status.
        assertEquals(TransportOutcome.transportError, metadata.outcome)
        assertNull(metadata.statusCode)
        assertEquals(emptyList(), metadata.headers)
    }

    /**
     * Keeps a service error beside its status and repeated headers.
     */
    @Test
    fun keepsStatusAndRepeatedHeadersBesideTheOutcome() {
        val headers =
            mutableListOf(
                HeaderField.of("X-Trace", "one"),
                HeaderField.of("x-trace", "two"),
            )
        val metadata =
            TransportResponseMetadata(
                outcome = TransportOutcome.serviceError,
                statusCode = 429,
                headers = headers,
            )
        headers.clear()

        // The status is not rewritten from the outcome, and both header occurrences remain.
        assertEquals(TransportOutcome.serviceError, metadata.outcome)
        assertEquals(429, metadata.statusCode)
        assertEquals(listOf("one", "two"), metadata.headers.map { header -> header.value })
        assertFailsWith<UnsupportedOperationException> {
            addHeader(metadata.headers, HeaderField.of("X-Extra", "later"))
        }
    }
}

/**
 * Adds [header] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addHeader(
    headers: List<HeaderField>,
    header: HeaderField,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = headers as java.util.List<HeaderField>
    platformList.add(header)
}

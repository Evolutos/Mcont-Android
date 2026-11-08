// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Checks an encoded transport request and its lack of authorization state.
 */
class TransportRequestTest {
    /**
     * Stores the method, URL, repeated fields, and encoded body.
     */
    @Test
    fun storesTheEncodedRequest() {
        val headers = mutableListOf(HeaderField.of("Accept", "text/plain"), HeaderField.of("Accept", "application/json"))
        val query = mutableListOf(QueryField.of("q", "one"), QueryField.of("q", "two"))
        val request =
            TransportRequest(
                method = " POST ",
                url = UriValue.absolute("https://api.example/v1/chat"),
                headers = headers,
                query = query,
                body = ImmutableBytes.copyOf(byteArrayOf(1, 2)),
            )
        headers.clear()
        query.clear()

        // The method is not trimmed, both occurrences remain, and the body is the encoded bytes.
        assertEquals(" POST ", request.method)
        assertEquals("https://api.example/v1/chat", request.url.value)
        assertEquals(listOf("text/plain", "application/json"), request.headers.map { header -> header.value })
        assertEquals(listOf("one", "two"), request.query.map { field -> field.value })
        assertEquals(listOf<Byte>(1, 2), request.body.toByteArray().toList())
        assertFailsWith<UnsupportedOperationException> {
            addHeader(request.headers, HeaderField.of("X-Extra", "later"))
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

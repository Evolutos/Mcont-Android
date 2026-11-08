// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Checks omitted service-access fields and the endpoint policy.
 */
class ServiceAccessTest {
    /**
     * Stores an omitted layer as null scalars and empty collections.
     */
    @Test
    fun allowsEveryFieldToBeOmitted() {
        val access = ServiceAccess()

        // Omission is null or empty. It is not a placeholder endpoint or scheme.
        assertNull(access.endpoint)
        assertNull(access.authorization)
        assertEquals(emptyList(), access.headers)
        assertEquals(emptyList(), access.query)
        assertNull(access.apiVersion)
        assertNull(access.projectId)
        assertNull(access.tenantId)
        assertEquals(emptyList(), access.extensions.members)
    }

    /**
     * Keeps an absolute HTTP endpoint, optional strings, and ordered occurrences.
     */
    @Test
    fun keepsALegalEndpointAndTheSuppliedFields() {
        val endpoint = UriValue.absolute("HTTPS://api.example:443/v1?x=1")
        val headers = mutableListOf(HeaderField.of("Accept", " text/plain "))
        val query = mutableListOf(QueryField.of("Region", " us "))
        val extensions = JsonValue.ObjectValue.of(listOf("stream" to JsonValue.BooleanValue(true)))
        val access =
            ServiceAccess(
                endpoint = endpoint,
                authorization = KindOnlyAuthorization(OpenIdentifier.of("authorization.bearer")),
                headers = headers,
                query = query,
                apiVersion = "",
                projectId = " project ",
                tenantId = "tenant",
                extensions = extensions,
            )
        headers.clear()
        query.clear()

        // The endpoint text is not rewritten, and later edits to the input lists do not change the layer.
        assertEquals("HTTPS://api.example:443/v1?x=1", access.endpoint?.value)
        assertEquals(OpenIdentifier.of("authorization.bearer"), access.authorization?.kind)
        assertEquals(listOf(HeaderField.of("Accept", " text/plain ")), access.headers)
        assertEquals(listOf(QueryField.of("Region", " us ")), access.query)
        assertEquals("", access.apiVersion)
        assertEquals(" project ", access.projectId)
        assertEquals(JsonValue.BooleanValue(true), access.extensions["stream"])
        assertFailsWith<UnsupportedOperationException> {
            addHeader(access.headers, HeaderField.of("X-Extra", "1"))
        }
    }

    /**
     * Rejects a relative reference, userinfo, a fragment, and a non-decimal port.
     */
    @Test
    fun rejectsAnEndpointThatIsNotAnHttpService() {
        assertFailsWith<IllegalArgumentException> {
            ServiceAccess(endpoint = UriValue.relative("/v1"))
        }
        assertFailsWith<IllegalArgumentException> {
            ServiceAccess(endpoint = UriValue.absolute("ftp://files.example/model"))
        }
        assertFailsWith<IllegalArgumentException> {
            ServiceAccess(endpoint = UriValue.absolute("https://user:secret@api.example/v1"))
        }
        assertFailsWith<IllegalArgumentException> {
            ServiceAccess(endpoint = UriValue.absolute("https://api.example/v1#section"))
        }
        assertFailsWith<IllegalArgumentException> {
            ServiceAccess(endpoint = UriValue.absolute("https://api.example:http/v1"))
        }
        assertTrue(ServiceAccess(endpoint = UriValue.absolute("https://[2001:db8::1]:8443/v1")).endpoint is UriValue.Absolute)
    }
}

/**
 * Authorization description that stores only its kind.
 */
private class KindOnlyAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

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

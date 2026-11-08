// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.UriValue

/**
 * Encoded request that a transport can send.
 *
 * [method] and [url] are stored as supplied. [headers] and [query] are ordered
 * snapshots, including repeated names. [body] is already encoded. This value
 * has no authorization state: it does not record whether a handler has applied
 * a credential, and it does not apply one itself.
 */
class TransportRequest private constructor(
    val method: String,
    val url: UriValue,
    val headers: List<HeaderField>,
    val query: List<QueryField>,
    val body: ImmutableBytes,
) {
    /**
     * Compares the method, URL, snapshots, and body.
     */
    override fun equals(other: Any?): Boolean {
        // Header and query order are part of the request. Authorization is not a field.
        if (other !is TransportRequest) {
            return false
        }
        return method == other.method &&
            url == other.url &&
            headers == other.headers &&
            query == other.query &&
            body == other.body
    }

    /**
     * Hashes the method, URL, snapshots, and body.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(method, url, headers, query, body)
    }

    /**
     * Returns the method, URL, snapshots, and body size.
     */
    override fun toString(): String {
        // The body is described by its size so the encoded bytes are not printed.
        return "TransportRequest(method=$method, url=$url, headers=$headers, query=$query, body=$body)"
    }

    /**
     * Builds one encoded transport request.
     */
    companion object {
        /**
         * Returns a request that snapshots [headers] and [query].
         *
         * [method] is not trimmed. [body] is the encoded body already held by
         * the caller. No authorization flag is stored.
         */
        operator fun invoke(
            method: String,
            url: UriValue,
            headers: List<HeaderField> = emptyList(),
            query: List<QueryField> = emptyList(),
            body: ImmutableBytes = ImmutableBytes.EMPTY,
        ): TransportRequest {
            // copyOf detaches the occurrence lists from lists the caller can still modify.
            return TransportRequest(
                method,
                url,
                java.util.List.copyOf(headers),
                java.util.List.copyOf(query),
                body,
            )
        }
    }
}

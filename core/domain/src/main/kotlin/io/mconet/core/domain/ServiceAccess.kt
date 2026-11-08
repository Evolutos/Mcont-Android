// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One configuration layer's connection to a model service.
 *
 * Every field may be omitted. A null scalar or [authorization] means this layer
 * did not supply that value. Empty [headers], [query], and [extensions] mean
 * this layer contributed no occurrences and no extension members. A present
 * [endpoint] must be an absolute `http` or `https` URI with a host, no userinfo,
 * and no fragment. The original endpoint text is kept.
 */
class ServiceAccess private constructor(
    val endpoint: UriValue?,
    val authorization: Authorization?,
    val headers: List<HeaderField>,
    val query: List<QueryField>,
    val apiVersion: String?,
    val projectId: String?,
    val tenantId: String?,
    val extensions: JsonValue.ObjectValue,
) {
    init {
        // A missing endpoint is omission. A present one must already satisfy the
        // service endpoint policy before the snapshots are stored.
        if (endpoint != null) {
            requireServiceEndpoint(endpoint)
        }
    }

    /**
     * Compares every field of this configuration layer.
     */
    override fun equals(other: Any?): Boolean {
        // Header and query order is part of the value. Omitted fields match only
        // another layer that also omitted them.
        if (other !is ServiceAccess) {
            return false
        }
        return endpoint == other.endpoint &&
            authorization == other.authorization &&
            headers == other.headers &&
            query == other.query &&
            apiVersion == other.apiVersion &&
            projectId == other.projectId &&
            tenantId == other.tenantId &&
            extensions == other.extensions
    }

    /**
     * Hashes every field of this configuration layer.
     */
    override fun hashCode(): Int {
        // The hash covers the same fields as equality, including empty collections.
        return java.util.Objects.hash(
            endpoint,
            authorization,
            headers,
            query,
            apiVersion,
            projectId,
            tenantId,
            extensions,
        )
    }

    /**
     * Returns the fields supplied by this configuration layer.
     */
    override fun toString(): String {
        // The description lists this layer only. It does not merge another layer.
        return "ServiceAccess(endpoint=$endpoint, authorization=$authorization, headers=$headers, " +
            "query=$query, apiVersion=$apiVersion, projectId=$projectId, tenantId=$tenantId, " +
            "extensions=$extensions)"
    }

    /**
     * Builds one service-access layer.
     */
    companion object {
        /**
         * Returns a layer that snapshots [headers], [query], and [extensions].
         *
         * Omitted scalars and [authorization] stay null. Empty collections stay
         * empty. A supplied string is stored without trimming, including when it
         * is empty. [endpoint] is stored as given when it is an absolute HTTP or
         * HTTPS URI without userinfo or a fragment.
         *
         * @throws IllegalArgumentException when [endpoint] is present and is not
         * an allowed service endpoint.
         */
        operator fun invoke(
            endpoint: UriValue? = null,
            authorization: Authorization? = null,
            headers: List<HeaderField> = emptyList(),
            query: List<QueryField> = emptyList(),
            apiVersion: String? = null,
            projectId: String? = null,
            tenantId: String? = null,
            extensions: JsonValue.ObjectValue = JsonValue.ObjectValue.of(emptyList()),
        ): ServiceAccess {
            // copyOf detaches the occurrence lists from a collection the caller can still change.
            return ServiceAccess(
                endpoint,
                authorization,
                java.util.List.copyOf(headers),
                java.util.List.copyOf(query),
                apiVersion,
                projectId,
                tenantId,
                extensions,
            )
        }
    }
}

/**
 * Checks that [endpoint] is an absolute HTTP or HTTPS URI for a service.
 *
 * The check accepts a host, an optional decimal port, a path, and a query.
 * It rejects a relative reference, another scheme, userinfo, a fragment, and
 * an authority that does not separate the host from the port.
 *
 * @throws IllegalArgumentException when [endpoint] is not an allowed service endpoint.
 */
private fun requireServiceEndpoint(endpoint: UriValue) {
    // Relative references and non-HTTP schemes are not service endpoints.
    require(endpoint is UriValue.Absolute) {
        "A service endpoint must be an absolute HTTP or HTTPS URI."
    }
    val text = endpoint.value
    require(!text.contains('#')) {
        "A service endpoint must not contain a fragment."
    }
    val authorityMatch = HTTP_ENDPOINT_AUTHORITY.find(text)
    val authority = authorityMatch?.groupValues?.getOrNull(1)
    require(authority != null && !authority.contains('@')) {
        "A service endpoint must be an absolute HTTP or HTTPS URI without userinfo."
    }
    // A bracketed host may contain colons. Any other host may contain one
    // decimal port and no other colon.
    val hostAndPort =
        if (authority.startsWith("[")) {
            BRACKETED_ENDPOINT_AUTHORITY.matches(authority)
        } else {
            NAMED_ENDPOINT_AUTHORITY.matches(authority)
        }
    require(hostAndPort) {
        "A service endpoint must have a host and an optional decimal port."
    }
}

/**
 * Absolute HTTP or HTTPS prefix and the authority that follows it.
 *
 * The authority capture stops at the path, query, or fragment. Scheme case is ignored.
 */
private val HTTP_ENDPOINT_AUTHORITY: Regex =
    Regex("^https?://([^/?#]+)(?:[/?]|$)", RegexOption.IGNORE_CASE)

/**
 * Bracketed host with an optional decimal port.
 */
private val BRACKETED_ENDPOINT_AUTHORITY: Regex = Regex("^\\[[^\\]]+\\](?::[0-9]+)?$")

/**
 * Host without an extra colon, and an optional decimal port.
 */
private val NAMED_ENDPOINT_AUTHORITY: Regex = Regex("^[^:]+(?::[0-9]+)?$")

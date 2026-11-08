// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.TransportRequest

/**
 * Builds the encoded transport request from the validated plan and [body].
 *
 * [plan] supplies the method, operation path, and media type. [access] supplies
 * the endpoint, the other headers, and the query. The endpoint stays the
 * service base and the operation path is appended once. Query values stay in
 * the query collection. Authorization is not written onto the request.
 *
 * @throws ModelInteractionException when the endpoint is missing or the URL
 * cannot be formed.
 */
internal fun assembleTransportRequest(
    plan: ProtocolExecutionPlan,
    access: ServiceAccess,
    body: ImmutableBytes,
): TransportRequest {
    // The endpoint was required during access resolution. A missing one cannot form a URL.
    val endpoint =
        access.endpoint
            ?: throw ModelInteractionException(
                ModelInteractionError(
                    code = ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.resolution,
                    message = "Service access resolution requires an absolute endpoint and an authorization.",
                ),
            )
    val url = operationUrl(endpoint.value, plan.path)
    // A caller Content-Type would describe a different body. The plan type replaces it.
    val headers = ArrayList<HeaderField>(access.headers.size + 1)
    for (header in access.headers) {
        if (header.name != CONTENT_TYPE) {
            headers += header
        }
    }
    headers += HeaderField.of(CONTENT_TYPE, plan.primaryMediaType)
    return TransportRequest(
        method = plan.method,
        url = url,
        headers = headers,
        query = access.query,
        body = body,
    )
}

/**
 * Returns the absolute URL for [endpoint] and [path].
 *
 * A query on the endpoint stays after the operation path. The path is not
 * appended a second time.
 */
private fun operationUrl(
    endpoint: String,
    path: String,
): UriValue {
    // The query is kept as part of the endpoint text. The path is inserted before it.
    val queryAt = endpoint.indexOf('?')
    val beforeQuery = if (queryAt < 0) endpoint else endpoint.substring(0, queryAt)
    val query = if (queryAt < 0) "" else endpoint.substring(queryAt)
    val base = beforeQuery.trimEnd('/')
    val suffix =
        when {
            path.isEmpty() -> ""
            path.startsWith("/") -> path
            else -> "/$path"
        }
    val text = base + suffix + query
    return UriValue.parse(text)
        ?: throw ModelInteractionException(
            ModelInteractionError(
                code = ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.resolution,
                message = "The service endpoint and operation path could not be joined.",
            ),
        )
}

/** Header name stored for the encoded body type. */
private const val CONTENT_TYPE: String = "content-type"

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.InteractionPhase
import io.mconet.core.spi.Monitor
import io.mconet.core.spi.MonitoringEvent
import io.mconet.core.spi.TransportRequest

/**
 * Publishes one redacted observation of [request] before authorization runs.
 *
 * A null [monitor] publishes nothing. The event names the method, the URL
 * without query or fragment text, and only the `accept`, `content-length`,
 * and `content-type` headers. Query values contribute a count. The body
 * contributes its length. Authorization, cookie, and other header values are
 * omitted. The request is not modified and no handler is applied.
 */
internal suspend fun publishPreAuthorization(
    request: TransportRequest,
    monitor: Monitor?,
) {
    // No monitor means this call has nothing to observe. Authorization still has not run.
    if (monitor == null) {
        return
    }
    monitor.onEvent(preAuthorizationEvent(request))
}

/**
 * Returns the pre-authorization event for [request].
 */
private fun preAuthorizationEvent(request: TransportRequest): MonitoringEvent {
    // The phase is authorization because the handler has not been applied yet.
    return MonitoringEvent(
        name = PRE_AUTHORIZATION_EVENT,
        phase = InteractionPhase.authorization,
        message = redactedMessage(request),
    )
}

/**
 * Returns the observation text for [request] without secrets or body bytes.
 */
private fun redactedMessage(request: TransportRequest): String {
    // Query and fragment text can carry a credential, so the URL stops before them.
    val withoutQuery = request.url.value.substringBefore('?')
    val url = withoutQuery.substringBefore('#')
    val parts = ArrayList<String>()
    parts += request.method
    parts += url
    for (header in request.headers) {
        // Dropped names are not read into the text. Only the three safe names are copied.
        if (header.name in SAFE_HEADER_NAMES) {
            parts += header.name + "=" + header.value
        }
    }
    parts += "queryCount=" + request.query.size
    parts += "bodyBytes=" + request.body.size
    return parts.joinToString(separator = " ")
}

/** Event name published before an authorization handler runs. */
private const val PRE_AUTHORIZATION_EVENT: String = "interaction.request.pre_authorization"

/** Header names whose values may appear in the observation. */
private val SAFE_HEADER_NAMES: Set<String> = setOf("accept", "content-length", "content-type")

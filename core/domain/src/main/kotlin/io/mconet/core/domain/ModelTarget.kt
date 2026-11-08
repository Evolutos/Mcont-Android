// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Service, protocol, and model selected for one interaction.
 *
 * [serviceId], [protocolId], and [modelName] stay separate. The model name is
 * not parsed, and it is not used to infer the protocol or the service. An
 * optional [deploymentId] names a service-side deployment and is stored as
 * supplied, including its spaces. The target does not carry an endpoint or
 * authorization.
 */
data class ModelTarget(
    /** Service being addressed. */
    val serviceId: OpenIdentifier,
    /** Protocol used to select an adapter. */
    val protocolId: OpenIdentifier,
    /** Model name, preserved without splitting or trimming. */
    val modelName: String,
    /** Service-side deployment name, when the caller supplied one. */
    val deploymentId: String? = null,
)

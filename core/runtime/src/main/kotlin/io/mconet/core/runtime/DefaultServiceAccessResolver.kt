// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ServiceAccessResolver

/**
 * Merges four service-access layers into one access value.
 *
 * The layers, from highest to lowest, are the interaction override, the
 * request, the client default, and the integration access. A null layer is
 * skipped. A scalar or an authorization description comes from the highest
 * layer that has one. [ServiceAccess.headers], [ServiceAccess.query], and
 * [ServiceAccess.extensions] come from the highest layer whose collection is
 * non-empty; an empty collection contributes nothing. The merged value still
 * needs an endpoint and an authorization description, or the result is
 * [ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE]. This resolver does
 * not read a credential and does not modify the supplied layers.
 */
class DefaultServiceAccessResolver : ServiceAccessResolver {
    /**
     * Identity of the built-in access merger.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "default-service-access-resolver",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns the merged access, or one incomplete-access failure.
     *
     * A null argument means that layer was omitted. The failure message does
     * not include an endpoint or a credential.
     */
    override fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess> {
        // Highest layer first. A later layer fills only what the earlier layers omitted.
        val layers =
            listOf(
                serviceAccessOverride,
                requestServiceAccess,
                defaultServiceAccess,
                integrationServiceAccess,
            )
        val endpoint = firstScalar(layers) { layer -> layer.endpoint }
        val authorization = firstScalar(layers) { layer -> layer.authorization }
        if (endpoint == null || authorization == null) {
            // Flags name the missing fields. The endpoint and authorization values stay out of the failure.
            return incompleteAccess(missingEndpoint = endpoint == null, missingAuthorization = authorization == null)
        }
        return ProcessingResult.Success(
            ServiceAccess(
                endpoint = endpoint,
                authorization = authorization,
                headers = firstNonEmpty(layers) { layer -> layer.headers },
                query = firstNonEmpty(layers) { layer -> layer.query },
                apiVersion = firstScalar(layers) { layer -> layer.apiVersion },
                projectId = firstScalar(layers) { layer -> layer.projectId },
                tenantId = firstScalar(layers) { layer -> layer.tenantId },
                extensions = firstNonEmptyObject(layers),
            ),
        )
    }
}

/**
 * Returns the first non-null scalar selected from [layers].
 */
private fun <T> firstScalar(
    layers: List<ServiceAccess?>,
    select: (ServiceAccess) -> T?,
): T? {
    // A null layer and a null field are both omission. The search continues downward.
    for (layer in layers) {
        if (layer == null) {
            continue
        }
        val value = select(layer)
        if (value != null) {
            return value
        }
    }
    return null
}

/**
 * Returns the highest non-empty list, or an empty list when every layer omitted it.
 */
private fun <T> firstNonEmpty(
    layers: List<ServiceAccess?>,
    select: (ServiceAccess) -> List<T>,
): List<T> {
    // An empty list is not a value. It does not hide a lower layer's occurrences.
    for (layer in layers) {
        if (layer == null) {
            continue
        }
        val values = select(layer)
        if (values.isNotEmpty()) {
            return values
        }
    }
    return emptyList()
}

/**
 * Returns the highest non-empty extension object.
 */
private fun firstNonEmptyObject(layers: List<ServiceAccess?>): JsonValue.ObjectValue {
    // An empty object contributes no members, so a lower object can still supply them.
    for (layer in layers) {
        if (layer != null && layer.extensions.members.isNotEmpty()) {
            return layer.extensions
        }
    }
    return JsonValue.ObjectValue.of(emptyList())
}

/**
 * Returns the incomplete-access failure.
 *
 * [missingEndpoint] and [missingAuthorization] are the only details. The
 * diagnostic does not include an endpoint, a header, or an authorization value.
 */
private fun incompleteAccess(
    missingEndpoint: Boolean,
    missingAuthorization: Boolean,
): ProcessingResult<ServiceAccess> {
    // The error names the contract. The diagnostic names which required fields were absent.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.resolution,
            message = "Service access resolution requires an absolute endpoint and an authorization.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.resolution,
            message = "Resolved service access is missing a required field.",
            details =
                JsonValue.ObjectValue.of(
                    listOf(
                        "missingEndpoint" to JsonValue.BooleanValue(missingEndpoint),
                        "missingAuthorization" to JsonValue.BooleanValue(missingAuthorization),
                    ),
                ),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.ServiceAccessResolver
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * Adapter, access, and plan resolved before component selection.
 *
 * [plannedRequest] carries the merged access. [executionPlan] is the plan
 * returned for [settings]. The reader's presence already matches the mode.
 */
internal class ResolvedIntegration(
    /** Reader for a server stream, absent for every other mode. */
    val serverStreamReader: ServerStreamReader?,
    /** Adapter selected for this call. */
    val taskProtocolAdapter: TaskProtocolAdapter,
    /** Resolver that produced [resolvedServiceAccess]. */
    val serviceAccessResolver: ServiceAccessResolver,
    /** Access merged from the four layers. */
    val resolvedServiceAccess: ServiceAccess,
    /** Request copy that carries [resolvedServiceAccess]. */
    val plannedRequest: ModelRequest,
    /** Plan returned for [plannedRequest]. */
    val executionPlan: ProtocolExecutionPlan,
    /** Mode, policy, ceilings, and deadline for this call. */
    val settings: CallSettings,
)

/**
 * Selects the adapter, merges access, and prepares the plan.
 *
 * The caller's [request] is not modified. A planning failure or an unsupported
 * mode is thrown before a result exists.
 *
 * @throws io.mconet.core.domain.ModelInteractionException when the reader, adapter,
 * access, or plan cannot be resolved.
 */
internal fun resolveIntegration(
    request: ModelRequest,
    options: InteractionOptions,
    clientConfiguration: ModelClientConfiguration,
    integrationServiceAccess: ServiceAccess?,
    settings: CallSettings,
): ResolvedIntegration {
    // The reader is resolved before any adapter supports call. Other modes do not keep one.
    val serverStreamReader =
        resolveServerStreamReader(
            settings.mode,
            options.components,
            clientConfiguration.components,
        )
    // supports reads the task descriptor. A rejected adapter does not reach access resolution.
    val taskProtocolAdapter =
        selectTaskProtocolAdapter(
            request,
            settings.mode,
            options.components,
            clientConfiguration.components,
        )
    // An injected resolver replaces the default. Its result is not merged again.
    val serviceAccessResolver = selectServiceAccessResolver(options.components, clientConfiguration.components)
    val resolvedServiceAccess =
        resolveServiceAccess(
            serviceAccessResolver,
            request,
            options,
            clientConfiguration,
            integrationServiceAccess,
        )
    // The copy carries the merged access. The caller's request object is left unchanged.
    val plannedRequest = request.copy(serviceAccess = resolvedServiceAccess)
    val executionPlan = prepareExecutionPlan(taskProtocolAdapter, plannedRequest, settings.mode, settings.policy)
    return ResolvedIntegration(
        serverStreamReader,
        taskProtocolAdapter,
        serviceAccessResolver,
        resolvedServiceAccess,
        plannedRequest,
        executionPlan,
        settings,
    )
}

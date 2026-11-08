// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.InteractionMode
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.AuthorizationHandlerResolver
import io.mconet.core.spi.InteractionExecutionComponents
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.ServiceAccessResolver
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * Freezes the components selected for one call.
 *
 * The handler list uses the call list when that list is non-null, including
 * when it is empty. Otherwise it uses the client list, or an empty list when
 * the client also omitted it. The handler resolver uses the same call-over-client
 * rule, and [DefaultAuthorizationHandlerResolver] when both are absent. The
 * reader is the one already chosen for the mode. This function does not replace
 * a selected component and does not call [AuthorizationHandlerResolver.resolve].
 */
internal fun freezeExecutionSnapshot(
    mode: InteractionMode,
    taskProtocolAdapter: TaskProtocolAdapter,
    serviceAccessResolver: ServiceAccessResolver,
    selected: SelectedExecutionComponents,
    serverStreamReader: ServerStreamReader?,
    options: RuntimeComponents,
    client: RuntimeComponents,
    executionPlan: ProtocolExecutionPlan,
): InteractionExecutionComponents {
    // The snapshot copies the handler list. Later stages read this value instead of the sources.
    return InteractionExecutionComponents(
        mode = mode,
        taskProtocolAdapter = taskProtocolAdapter,
        serviceAccessResolver = serviceAccessResolver,
        payloadEncoder = selected.payloadEncoder,
        successPayloadDecoder = selected.successPayloadDecoder,
        errorPayloadDecoder = selected.errorPayloadDecoder,
        transport = selected.transport,
        serverStreamReader = serverStreamReader,
        authorizationHandlerResolver = selectAuthorizationHandlerResolver(options, client),
        authorizationHandlers = selectAuthorizationHandlers(options, client),
        executionPlan = executionPlan,
    )
}

/**
 * Returns the handler resolver for this call.
 *
 * The call slot replaces the client slot. Both absent uses the built-in selector.
 */
private fun selectAuthorizationHandlerResolver(
    options: RuntimeComponents,
    client: RuntimeComponents,
): AuthorizationHandlerResolver {
    // A new default instance is stateless. It is not combined with another resolver.
    return options.authorizationHandlerResolver
        ?: client.authorizationHandlerResolver
        ?: DefaultAuthorizationHandlerResolver()
}

/**
 * Returns the handler candidates for this call.
 *
 * A non-null call list replaces the client list, including an empty list.
 */
private fun selectAuthorizationHandlers(
    options: RuntimeComponents,
    client: RuntimeComponents,
): List<AuthorizationHandler> {
    // Null means the layer omitted the list. An empty list is an explicit choice.
    return options.authorizationHandlers ?: client.authorizationHandlers ?: emptyList()
}

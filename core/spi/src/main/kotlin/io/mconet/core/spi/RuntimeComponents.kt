// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Components supplied by one configuration layer.
 *
 * A null slot means this layer omitted that component. [authorizationHandlers]
 * uses null for omission and an empty list when this layer explicitly has no
 * candidates. A supplied handler list is snapshotted. This value does not
 * choose among layers or install a component that was left null.
 */
class RuntimeComponents private constructor(
    /** Adapter resolver supplied by this layer, when present. */
    val modelIntegrationResolver: ModelIntegrationResolver?,
    /** Protocol adapter supplied by this layer, when present. */
    val taskProtocolAdapter: TaskProtocolAdapter?,
    /** Access resolver supplied by this layer, when present. */
    val serviceAccessResolver: ServiceAccessResolver?,
    /** Payload encoder supplied by this layer, when present. */
    val payloadEncoder: PayloadEncoder?,
    /** Success decoder supplied by this layer, when present. */
    val successPayloadDecoder: PayloadDecoder?,
    /** Error decoder supplied by this layer, when present. */
    val errorPayloadDecoder: PayloadDecoder?,
    /** Transport supplied by this layer, when present. */
    val transport: Transport?,
    /** Server-stream reader supplied by this layer, when present. */
    val serverStreamReader: ServerStreamReader?,
    /** Authorization resolver supplied by this layer, when present. */
    val authorizationHandlerResolver: AuthorizationHandlerResolver?,
    /** Handler candidates supplied by this layer, when this layer set the list. */
    val authorizationHandlers: List<AuthorizationHandler>?,
) {
    /**
     * Compares every slot, including a missing handler list.
     */
    override fun equals(other: Any?): Boolean {
        // A null handler list matches only another omitted list. Component slots match by identity
        // unless the component type defines its own equality.
        if (other !is RuntimeComponents) {
            return false
        }
        return modelIntegrationResolver == other.modelIntegrationResolver &&
            taskProtocolAdapter == other.taskProtocolAdapter &&
            serviceAccessResolver == other.serviceAccessResolver &&
            payloadEncoder == other.payloadEncoder &&
            successPayloadDecoder == other.successPayloadDecoder &&
            errorPayloadDecoder == other.errorPayloadDecoder &&
            transport == other.transport &&
            serverStreamReader == other.serverStreamReader &&
            authorizationHandlerResolver == other.authorizationHandlerResolver &&
            authorizationHandlers == other.authorizationHandlers
    }

    /**
     * Hashes every slot.
     */
    override fun hashCode(): Int {
        // The hash follows the same slots as equality.
        return java.util.Objects.hash(
            modelIntegrationResolver,
            taskProtocolAdapter,
            serviceAccessResolver,
            payloadEncoder,
            successPayloadDecoder,
            errorPayloadDecoder,
            transport,
            serverStreamReader,
            authorizationHandlerResolver,
            authorizationHandlers,
        )
    }

    /**
     * Returns the slots supplied by this layer.
     */
    override fun toString(): String {
        // The text names the slots. It does not include a credential or a request body.
        return "RuntimeComponents(modelIntegrationResolver=$modelIntegrationResolver, " +
            "taskProtocolAdapter=$taskProtocolAdapter, serviceAccessResolver=$serviceAccessResolver, " +
            "payloadEncoder=$payloadEncoder, successPayloadDecoder=$successPayloadDecoder, " +
            "errorPayloadDecoder=$errorPayloadDecoder, transport=$transport, " +
            "serverStreamReader=$serverStreamReader, " +
            "authorizationHandlerResolver=$authorizationHandlerResolver, " +
            "authorizationHandlers=$authorizationHandlers)"
    }

    /**
     * Builds one layer of runtime components.
     */
    companion object {
        /**
         * Returns a layer that snapshots [authorizationHandlers] when the list is present.
         *
         * Each other argument stays null when this layer omitted that slot. A null handler
         * list is omission. An empty handler list is an explicit absence of candidates.
         */
        operator fun invoke(
            modelIntegrationResolver: ModelIntegrationResolver? = null,
            taskProtocolAdapter: TaskProtocolAdapter? = null,
            serviceAccessResolver: ServiceAccessResolver? = null,
            payloadEncoder: PayloadEncoder? = null,
            successPayloadDecoder: PayloadDecoder? = null,
            errorPayloadDecoder: PayloadDecoder? = null,
            transport: Transport? = null,
            serverStreamReader: ServerStreamReader? = null,
            authorizationHandlerResolver: AuthorizationHandlerResolver? = null,
            authorizationHandlers: List<AuthorizationHandler>? = null,
        ): RuntimeComponents {
            // copyOf detaches a supplied list from a list the caller can still modify.
            // A null list stays null so omission is distinct from an empty candidate list.
            return RuntimeComponents(
                modelIntegrationResolver,
                taskProtocolAdapter,
                serviceAccessResolver,
                payloadEncoder,
                successPayloadDecoder,
                errorPayloadDecoder,
                transport,
                serverStreamReader,
                authorizationHandlerResolver,
                authorizationHandlers?.let { handlers -> java.util.List.copyOf(handlers) },
            )
        }
    }
}

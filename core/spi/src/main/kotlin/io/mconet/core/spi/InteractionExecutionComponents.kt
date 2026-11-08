// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.InteractionMode

/**
 * Components selected for one interaction after resolution.
 *
 * Every slot except [serverStreamReader] is present. [serverStreamReader] is
 * present only when [mode] is [InteractionMode.serverStream]; every other mode,
 * including unary, keeps it null. [authorizationHandlers] may be empty and is
 * snapshotted. The values do not change after construction, and this type does
 * not send the request or replace a component.
 */
class InteractionExecutionComponents private constructor(
    /** Mode that decided whether a server-stream reader is present. */
    val mode: InteractionMode,
    /** Adapter selected for this interaction. */
    val taskProtocolAdapter: TaskProtocolAdapter,
    /** Access resolver selected for this interaction. */
    val serviceAccessResolver: ServiceAccessResolver,
    /** Encoder selected for this interaction. */
    val payloadEncoder: PayloadEncoder,
    /** Success decoder selected for this interaction. */
    val successPayloadDecoder: PayloadDecoder,
    /** Error decoder selected for this interaction. */
    val errorPayloadDecoder: PayloadDecoder,
    /** Transport selected for this interaction. */
    val transport: Transport,
    /** Reader selected for a server stream, absent for every other mode. */
    val serverStreamReader: ServerStreamReader?,
    /** Authorization resolver selected for this interaction. */
    val authorizationHandlerResolver: AuthorizationHandlerResolver,
    /** Handler candidates selected for this interaction. */
    val authorizationHandlers: List<AuthorizationHandler>,
    /** Execution plan selected for this interaction. */
    val executionPlan: ProtocolExecutionPlan,
) {
    init {
        // A server stream cannot run without its reader. Any other mode must not carry one.
        if (mode == InteractionMode.serverStream) {
            require(serverStreamReader != null) {
                "A server stream requires a reader."
            }
        } else {
            require(serverStreamReader == null) {
                "A reader is present only for a server stream."
            }
        }
    }

    /**
     * Compares the mode, the selected components, and the plan.
     */
    override fun equals(other: Any?): Boolean {
        // The reader is part of the snapshot, including when this mode requires it to be absent.
        if (other !is InteractionExecutionComponents) {
            return false
        }
        return mode == other.mode &&
            taskProtocolAdapter == other.taskProtocolAdapter &&
            serviceAccessResolver == other.serviceAccessResolver &&
            payloadEncoder == other.payloadEncoder &&
            successPayloadDecoder == other.successPayloadDecoder &&
            errorPayloadDecoder == other.errorPayloadDecoder &&
            transport == other.transport &&
            serverStreamReader == other.serverStreamReader &&
            authorizationHandlerResolver == other.authorizationHandlerResolver &&
            authorizationHandlers == other.authorizationHandlers &&
            executionPlan == other.executionPlan
    }

    /**
     * Hashes the mode, the selected components, and the plan.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(
            mode,
            taskProtocolAdapter,
            serviceAccessResolver,
            payloadEncoder,
            successPayloadDecoder,
            errorPayloadDecoder,
            transport,
            serverStreamReader,
            authorizationHandlerResolver,
            authorizationHandlers,
            executionPlan,
        )
    }

    /**
     * Returns the mode, the selected components, and the plan.
     */
    override fun toString(): String {
        // The text names the frozen slots. It does not include a credential or a body.
        return "InteractionExecutionComponents(mode=$mode, taskProtocolAdapter=$taskProtocolAdapter, " +
            "serviceAccessResolver=$serviceAccessResolver, payloadEncoder=$payloadEncoder, " +
            "successPayloadDecoder=$successPayloadDecoder, errorPayloadDecoder=$errorPayloadDecoder, " +
            "transport=$transport, serverStreamReader=$serverStreamReader, " +
            "authorizationHandlerResolver=$authorizationHandlerResolver, " +
            "authorizationHandlers=$authorizationHandlers, executionPlan=$executionPlan)"
    }

    /**
     * Builds one frozen execution snapshot.
     */
    companion object {
        /**
         * Returns a snapshot that copies [authorizationHandlers].
         *
         * [serverStreamReader] is required for [InteractionMode.serverStream] and
         * forbidden for every other mode. The handler list may be empty.
         *
         * @throws IllegalArgumentException when the reader does not match [mode].
         */
        operator fun invoke(
            mode: InteractionMode,
            taskProtocolAdapter: TaskProtocolAdapter,
            serviceAccessResolver: ServiceAccessResolver,
            payloadEncoder: PayloadEncoder,
            successPayloadDecoder: PayloadDecoder,
            errorPayloadDecoder: PayloadDecoder,
            transport: Transport,
            serverStreamReader: ServerStreamReader?,
            authorizationHandlerResolver: AuthorizationHandlerResolver,
            authorizationHandlers: List<AuthorizationHandler>,
            executionPlan: ProtocolExecutionPlan,
        ): InteractionExecutionComponents {
            // copyOf detaches the candidate list from a list the caller can still modify.
            return InteractionExecutionComponents(
                mode,
                taskProtocolAdapter,
                serviceAccessResolver,
                payloadEncoder,
                successPayloadDecoder,
                errorPayloadDecoder,
                transport,
                serverStreamReader,
                authorizationHandlerResolver,
                java.util.List.copyOf(authorizationHandlers),
                executionPlan,
            )
        }
    }
}

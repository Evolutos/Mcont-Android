// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionExecutionComponents
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.PayloadDecoder
import io.mconet.core.spi.PayloadEncoder
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.ServiceAccessResolver
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportRequest
import kotlin.time.Instant

/**
 * Settings resolved for one call before a payload is encoded.
 *
 * [request] is the normalized copy. [sourceRequest] is the instance the caller
 * passed in. [mode] comes from [InteractionOptions.mode] when that value is
 * present, and otherwise from the mode supplied to [execute]. [policy] and the
 * three byte ceilings use the same rule against the SDK defaults. [deadline]
 * is absent when the caller did not supply one. [serverStreamReader] is present
 * only for [InteractionMode.serverStream]; every other mode keeps it null even
 * when a reader was configured. The request target and task are not replaced
 * by [clientConfiguration]. [taskProtocolAdapter] is the adapter selected for
 * this call. [serviceAccessResolver] is the resolver that produced
 * [resolvedServiceAccess]. That merged access is also [request]'s access layer.
 * [executionPlan] is the plan returned by one [TaskProtocolAdapter.preparePlan]
 * call. [protocolPayload] is the unencoded payload from one
 * [TaskProtocolAdapter.buildRequest] call. A different plan returned with that
 * payload does not replace [executionPlan]. [encodedPayload] is that payload
 * encoded by [payloadEncoder]. The plan itself is not encoded.
 * [transportRequest] uses [executionPlan] for the method, path, and media type,
 * and the merged access for the endpoint, remaining headers, and query.
 * [authorizationHandler] is the one handler selected for the merged access.
 * [authorizedTransportRequest] is the request that handler returned.
 * [transportRequest] is the request observed before that call and is not
 * modified by it. [executionPlan] uses body-signing mode `none`; any other
 * mode fails before the handler is applied. [payloadEncoder],
 * [successPayloadDecoder], [errorPayloadDecoder], and
 * [transport] are the four selected instances. [executionComponents] is the
 * frozen snapshot of those choices, the handler resolver, and the handler
 * list. This value does not encode or send a model request.
 */
class PreparedInteraction internal constructor(
    /** Normalized request for this call. */
    val request: ModelRequest,
    /** Request instance supplied by the caller. */
    val sourceRequest: ModelRequest,
    /** Mode later stages must use. */
    val mode: InteractionMode,
    /** Compatibility strategy for this call. */
    val policy: CompatibilityPolicy,
    /** Maximum bytes accepted for one unary response body. */
    val maxResponseBodyBytes: Long,
    /** Maximum bytes collected from a streaming error body. */
    val maxStreamingErrorBodyBytes: Long,
    /** Maximum bytes accepted for one streaming frame. */
    val maxFrameBytes: Long,
    /** Absolute deadline, when the caller supplied one. */
    val deadline: Instant?,
    /** Reader required by a server stream, absent for every other mode. */
    val serverStreamReader: ServerStreamReader?,
    /** Adapter selected for this call. */
    val taskProtocolAdapter: TaskProtocolAdapter,
    /** Resolver that produced [resolvedServiceAccess]. */
    val serviceAccessResolver: ServiceAccessResolver,
    /** Access merged from the four layers and written onto [request]. */
    val resolvedServiceAccess: ServiceAccess,
    /** Plan returned for this call. It has not been encoded or sent. */
    val executionPlan: ProtocolExecutionPlan,
    /** Unencoded payload. The validated [executionPlan] still governs it. */
    val protocolPayload: ErasedRuntimeValue,
    /** Bytes produced from [protocolPayload]. The plan was not encoded. */
    val encodedPayload: ImmutableBytes,
    /** Encoded request observed before authorization. It is not sent. */
    val transportRequest: TransportRequest,
    /** Handler selected for the merged authorization. It has been applied once. */
    val authorizationHandler: AuthorizationHandler,
    /** Request returned by [authorizationHandler]. It has not been sent. */
    val authorizedTransportRequest: TransportRequest,
    /** Encoder selected for the request payload. */
    val payloadEncoder: PayloadEncoder,
    /** Decoder selected for a success payload. */
    val successPayloadDecoder: PayloadDecoder,
    /** Decoder selected for an error payload. */
    val errorPayloadDecoder: PayloadDecoder,
    /** Transport selected for the call. */
    val transport: Transport,
    /** Frozen components for this call. Later stages do not replace them. */
    val executionComponents: InteractionExecutionComponents,
    /** Client defaults visible to later stages. */
    val clientConfiguration: ModelClientConfiguration,
    /** Options supplied for this call. */
    val options: InteractionOptions,
)

/**
 * Returns the prepared interaction for one authorized call.
 *
 * [pieces] supplies the payload, the request observed before authorization,
 * and the request the handler returned. [resolved] still supplies the validated
 * plan. This function does not apply the handler again and does not send.
 */
internal fun PreparedPieces.toInteraction(
    sourceRequest: ModelRequest,
    resolved: ResolvedIntegration,
    selected: SelectedExecutionComponents,
    executionComponents: InteractionExecutionComponents,
    clientConfiguration: ModelClientConfiguration,
    options: InteractionOptions,
): PreparedInteraction {
    // The authorized request is stored beside the pre-authorization request.
    return PreparedInteraction(
        request = materializedRequest,
        sourceRequest = sourceRequest,
        mode = resolved.settings.mode,
        policy = resolved.settings.policy,
        maxResponseBodyBytes = resolved.settings.maxResponseBodyBytes,
        maxStreamingErrorBodyBytes = resolved.settings.maxStreamingErrorBodyBytes,
        maxFrameBytes = resolved.settings.maxFrameBytes,
        deadline = resolved.settings.deadline,
        serverStreamReader = resolved.serverStreamReader,
        taskProtocolAdapter = resolved.taskProtocolAdapter,
        serviceAccessResolver = resolved.serviceAccessResolver,
        resolvedServiceAccess = resolved.resolvedServiceAccess,
        executionPlan = resolved.executionPlan,
        protocolPayload = protocolPayload,
        encodedPayload = encodedPayload,
        transportRequest = transportRequest,
        authorizationHandler = authorizationHandler,
        authorizedTransportRequest = authorizedTransportRequest,
        payloadEncoder = selected.payloadEncoder,
        successPayloadDecoder = selected.successPayloadDecoder,
        errorPayloadDecoder = selected.errorPayloadDecoder,
        transport = selected.transport,
        executionComponents = executionComponents,
        clientConfiguration = clientConfiguration,
        options = options,
    )
}

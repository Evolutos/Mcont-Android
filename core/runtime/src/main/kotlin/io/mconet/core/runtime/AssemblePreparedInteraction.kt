// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ModelRequest
import io.mconet.core.spi.InteractionExecutionComponents
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration

/**
 * Reads request images and builds the unencoded payload after the snapshot exists.
 *
 * The caller's [sourceRequest] is not modified. Image bytes are copied or read
 * before [buildProtocolRequest]. The stored plan remains the validated plan.
 * A redacted observation is published after the transport request exists and
 * before any authorization handler runs. The handler is selected and then the
 * validated plan's body-signing mode is checked. A mode other than `none`
 * fails before that handler is applied.
 */
internal suspend fun assemblePreparedInteraction(
    sourceRequest: ModelRequest,
    resolved: ResolvedIntegration,
    selected: SelectedExecutionComponents,
    executionComponents: InteractionExecutionComponents,
    clientConfiguration: ModelClientConfiguration,
    options: InteractionOptions,
): PreparedInteraction {
    // Image bytes are read after the snapshot and before any credential or model send.
    val materializedRequest =
        materializeImageArtifacts(
            resolved.plannedRequest,
            clientConfiguration.imageSourceReader,
            clientConfiguration.maxImageBytes,
        )
    // The payload is unencoded. A plan returned with it does not replace the validated plan.
    val protocolPayload =
        buildProtocolRequest(
            resolved.taskProtocolAdapter,
            materializedRequest,
            resolved.executionPlan,
        )
    // Only the payload is encoded. The validated plan is not passed to the encoder.
    val encodedPayload = selected.payloadEncoder.encode(protocolPayload)
    // The method and path come from the validated plan. A plan returned by buildRequest is not used.
    val transportRequest =
        assembleTransportRequest(
            resolved.executionPlan,
            resolved.resolvedServiceAccess,
            encodedPayload,
        )
    // The observation cannot see the body, query values, or an authorization header.
    publishPreAuthorization(transportRequest, options.monitor)
    // Selection happens after the snapshot and before the signing gate or send.
    val authorizationHandler =
        selectAuthorizationHandler(
            executionComponents,
            resolved.resolvedServiceAccess.authorization,
        )
    // The validated plan is the one that was checked. A handler is not applied here.
    requireSupportedBodySigningMode(resolved.executionPlan.bodySigningMode)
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
        payloadEncoder = selected.payloadEncoder,
        successPayloadDecoder = selected.successPayloadDecoder,
        errorPayloadDecoder = selected.errorPayloadDecoder,
        transport = selected.transport,
        executionComponents = executionComponents,
        clientConfiguration = clientConfiguration,
        options = options,
    )
}

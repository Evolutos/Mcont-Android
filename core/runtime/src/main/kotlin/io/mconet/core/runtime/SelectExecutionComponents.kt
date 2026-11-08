// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.RuntimeComponent
import io.mconet.core.spi.RuntimeComponents

/**
 * Selects the four single-value roles.
 *
 * Each role uses interaction, then client, then exactly one integration
 * candidate, then the SDK default. A present interaction or client instance
 * is final: lower tiers are not inspected. Two integration candidates fail
 * even when an SDK default exists. Other runtime slots are not selected here.
 *
 * @throws ModelInteractionException when a role has no component or several
 * integration candidates.
 */
internal fun selectExecutionComponents(
    options: RuntimeComponents,
    client: RuntimeComponents,
    sources: ExecutionComponentSources,
): SelectedExecutionComponents {
    // The four roles are independent. One role's explicit instance does not fill another role.
    return SelectedExecutionComponents(
        payloadEncoder =
            selectSingleComponent(
                ENCODER_ROLE,
                options.payloadEncoder,
                client.payloadEncoder,
                sources.integrationPayloadEncoders,
                sources.sdkPayloadEncoder,
            ),
        successPayloadDecoder =
            selectSingleComponent(
                SUCCESS_DECODER_ROLE,
                options.successPayloadDecoder,
                client.successPayloadDecoder,
                sources.integrationSuccessPayloadDecoders,
                sources.sdkSuccessPayloadDecoder,
            ),
        errorPayloadDecoder =
            selectSingleComponent(
                ERROR_DECODER_ROLE,
                options.errorPayloadDecoder,
                client.errorPayloadDecoder,
                sources.integrationErrorPayloadDecoders,
                sources.sdkErrorPayloadDecoder,
            ),
        transport =
            selectSingleComponent(
                TRANSPORT_ROLE,
                options.transport,
                client.transport,
                sources.integrationTransports,
                sources.sdkTransport,
            ),
    )
}

/**
 * Returns the one component for [role].
 *
 * A non-null [interaction] or [client] instance is returned without reading
 * [integration] or [sdkDefault]. [integration] is ambiguous when it contains
 * more than one instance.
 *
 * @throws ModelInteractionException when the role cannot be filled by one instance.
 */
internal fun <T : RuntimeComponent> selectSingleComponent(
    role: String,
    interaction: T?,
    client: T?,
    integration: List<T>,
    sdkDefault: T?,
): T {
    // A direct instance is final. Its descriptor is not compared with a lower tier.
    if (interaction != null) {
        return interaction
    }
    if (client != null) {
        return client
    }
    // Several integration candidates are a conflict. Their order is not a ranking.
    if (integration.size > 1) {
        throw ModelInteractionException(ambiguousSelection(role, integration.size).error)
    }
    val integrationComponent = integration.firstOrNull()
    if (integrationComponent != null) {
        return integrationComponent
    }
    if (sdkDefault != null) {
        return sdkDefault
    }
    throw ModelInteractionException(missingComponent(role).error)
}

/**
 * Returns the ambiguous-integration failure for [role].
 *
 * [candidateCount] is the only count recorded. The message does not name an instance.
 */
internal fun ambiguousSelection(
    role: String,
    candidateCount: Int,
): ProcessingResult.Failure {
    // The diagnostic keeps the role and the count. The error message stays the same for every role.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.AMBIGUOUS_COMPONENT_SELECTION,
            category = ErrorCategory.invalidComponentConfiguration,
            phase = InteractionPhase.resolution,
            message = "Multiple components matched the same required execution role.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.AMBIGUOUS_COMPONENT_SELECTION,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.resolution,
            message = "A single execution role must resolve to exactly one component.",
            details =
                JsonValue.ObjectValue.of(
                    listOf(
                        "roleId" to JsonValue.StringValue(role),
                        "candidateCount" to JsonValue.NumberValue.of(candidateCount),
                    ),
                ),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Returns the missing-component failure for [role].
 *
 * The message does not include [role]. The diagnostic does.
 */
internal fun missingComponent(role: String): ProcessingResult.Failure {
    // No candidate exists, so the diagnostic names the role and no component.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.COMPONENT_NOT_FOUND,
            category = ErrorCategory.invalidComponentConfiguration,
            phase = InteractionPhase.resolution,
            message = "No component is available for a required execution role.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.COMPONENT_NOT_FOUND,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.resolution,
            message = "A required execution role has no component implementation.",
            details = JsonValue.ObjectValue.of(listOf("roleId" to JsonValue.StringValue(role))),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/** Role id for the request encoder. */
internal const val ENCODER_ROLE: String = "codec.request.encoder"

/** Role id for the success decoder. */
internal const val SUCCESS_DECODER_ROLE: String = "codec.response.success-decoder"

/** Role id for the error decoder. */
internal const val ERROR_DECODER_ROLE: String = "codec.response.error-decoder"

/** Role id for the transport. */
internal const val TRANSPORT_ROLE: String = "transport.request"

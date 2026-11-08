// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.ProtocolExecutionPlan

/**
 * Checks the selected ports and the plan's required capabilities.
 *
 * The encoder's request port must be the plan's request type. Each decoder's
 * response port must be the plan type for that outcome. A missing port and a
 * different port both stop the call; a lower-priority component is not tried.
 * Every capability on the plan must appear on one of the four selected
 * descriptors. The plan's media type is not required to be JSON, and this
 * function does not encode, decode, or send.
 *
 * @throws ModelInteractionException when a port is missing or different, or a
 * required capability is absent.
 */
internal fun validateExecutionContracts(
    plan: ProtocolExecutionPlan,
    selected: SelectedExecutionComponents,
) {
    // The three ports are independent. The first mismatch stops the later checks.
    requireMatchingPort(ENCODER_ROLE, selected.payloadEncoder.descriptor.requestTypeId, plan.requestTypeId)
    requireMatchingPort(
        SUCCESS_DECODER_ROLE,
        selected.successPayloadDecoder.descriptor.responseTypeId,
        plan.successTypeId,
    )
    requireMatchingPort(
        ERROR_DECODER_ROLE,
        selected.errorPayloadDecoder.descriptor.responseTypeId,
        plan.errorTypeId,
    )
    val provided =
        selected.payloadEncoder.descriptor.capabilities +
            selected.successPayloadDecoder.descriptor.capabilities +
            selected.errorPayloadDecoder.descriptor.capabilities +
            selected.transport.descriptor.capabilities
    // Extra capabilities on a component are ignored. Only the plan's set is required.
    for (capability in plan.capabilities) {
        if (capability !in provided) {
            throw ModelInteractionException(unsupportedCapability(capability).error)
        }
    }
}

/**
 * Requires [actual] to be the same identifier as [required].
 *
 * A null [actual] is a missing port. A different identifier is a mismatch.
 * Neither message includes the identifier text.
 *
 * @throws ModelInteractionException when the port is missing or different.
 */
private fun requireMatchingPort(
    role: String,
    actual: OpenIdentifier?,
    required: OpenIdentifier,
) {
    // Absence and a conflicting declaration are different codes. Both are final.
    if (actual == null) {
        throw ModelInteractionException(missingTypePort(role).error)
    }
    if (actual != required) {
        throw ModelInteractionException(mismatchedTypePort(role).error)
    }
}

/**
 * Returns the failure for a selected component that omits its port.
 *
 * The diagnostic names the role and the missing type-id aspect. It does not
 * name the required identifier.
 */
internal fun missingTypePort(role: String): ProcessingResult.Failure {
    // A missing declaration cannot be treated as a match against the plan.
    return typeContractFailure(
        code = ModelInteractionErrorCodes.INVALID_COMPONENT_TYPE_CONTRACT,
        message = "Adjacent component type contracts are incompatible.",
        diagnosticMessage = "A producer output cannot connect to the adjacent consumer input.",
        details =
            listOf(
                "roleId" to JsonValue.StringValue(role),
                "aspect" to JsonValue.StringValue("type_id"),
            ),
    )
}

/**
 * Returns the failure for a selected port that is not the plan's port.
 *
 * The diagnostic names the role. It does not repeat either identifier.
 */
internal fun mismatchedTypePort(role: String): ProcessingResult.Failure {
    // The explicit port is final. Selection does not replace it with another component.
    return typeContractFailure(
        code = ModelInteractionErrorCodes.COMPONENT_TYPE_MISMATCH,
        message = "The selected component does not satisfy the protocol plan.",
        diagnosticMessage = "The selected component has an incompatible port contract.",
        details = listOf("roleId" to JsonValue.StringValue(role)),
    )
}

/**
 * Returns the failure for one required capability that no selected component provides.
 *
 * [capability] is recorded only in the diagnostic.
 */
internal fun unsupportedCapability(capability: OpenIdentifier): ProcessingResult.Failure {
    // The id is diagnostic context. The error message stays the same for every capability.
    val error =
        ModelInteractionError(
            code = ModelInteractionErrorCodes.UNSUPPORTED_CAPABILITY,
            category = ErrorCategory.unsupportedFeature,
            phase = InteractionPhase.resolution,
            message = "A required interaction capability is unavailable.",
        )
    val diagnostic =
        Diagnostic(
            code = ModelInteractionErrorCodes.UNSUPPORTED_CAPABILITY,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.resolution,
            message = "No selected component provides a required capability.",
            details = JsonValue.ObjectValue.of(listOf("capabilityId" to JsonValue.StringValue(capability.value))),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Returns one type-contract failure.
 *
 * [details] are the only structured fields. They must not include a type id.
 */
private fun typeContractFailure(
    code: String,
    message: String,
    diagnosticMessage: String,
    details: List<Pair<String, JsonValue>>,
): ProcessingResult.Failure {
    // The phase is the type check. It is not request validation or transport.
    val error =
        ModelInteractionError(
            code = code,
            category = ErrorCategory.invalidComponentConfiguration,
            phase = TYPE_CONTRACT_PHASE,
            message = message,
        )
    val diagnostic =
        Diagnostic(
            code = code,
            severity = Diagnostic.Severity.Error,
            phase = TYPE_CONTRACT_PHASE,
            message = diagnosticMessage,
            details = JsonValue.ObjectValue.of(details),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Phase for a port contract that cannot connect.
 *
 * This is not one of the eight standard phase constants. The text matches the
 * type-check stage.
 */
private val TYPE_CONTRACT_PHASE: InteractionPhase = InteractionPhase.of("component_type_validation")

// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.ProtocolExecutionPlan

/**
 * Returns the chat-completions plan for [request], or a planning failure.
 *
 * A matching request plans `POST /chat/completions` with media type
 * `application/json`, suffix `json`, and [bodySigningMode] `none`. The request
 * and success ports are the chat request and chat response. The error port is
 * `json.value`, which is the generic error decoder. [policy] does not add or
 * remove fields. No credential is read.
 * A missing endpoint returns [ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT].
 * A missing authorization returns [ModelInteractionErrorCodes.MISSING_AUTHORIZATION].
 */
fun prepareOpenAiChatCompletionPlan(
    request: ModelRequest,
    mode: InteractionMode,
    policy: CompatibilityPolicy,
): ProcessingResult<ProtocolExecutionPlan> {
    // The policy is part of planning input. This plan has no field that changes with it.
    require(policy.value.isNotEmpty()) {
        "Compatibility policy must name a mode."
    }
    val rejected = rejectedPlan(request, mode)
    if (rejected != null) {
        return rejected
    }
    return ProcessingResult.Success(chatPlan())
}

/**
 * Returns the failure for a request this plan cannot describe, or null when it can.
 *
 * Endpoint is checked before authorization. A credential source on the
 * authorization is not called.
 */
private fun rejectedPlan(
    request: ModelRequest,
    mode: InteractionMode,
): ProcessingResult.Failure? {
    val access = request.serviceAccess
    val code =
        when {
            request.target.protocolId.value != CHAT_COMPLETIONS_PROTOCOL ->
                ModelInteractionErrorCodes.UNSUPPORTED_PROTOCOL
            request.task.descriptor.type.value != CONVERSATION_GENERATE_TASK ->
                ModelInteractionErrorCodes.UNSUPPORTED_TASK
            mode != InteractionMode.unary && mode != InteractionMode.serverStream ->
                ModelInteractionErrorCodes.UNSUPPORTED_MODE
            access?.endpoint == null -> ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT
            access.authorization == null -> ModelInteractionErrorCodes.MISSING_AUTHORIZATION
            else -> null
        }
    if (code == null) {
        return null
    }
    return planningFailure(code)
}

/**
 * Returns the fixed chat-completions plan.
 *
 * The path stays `/chat/completions` and is not joined to an endpoint. The
 * suffix is `json` without a leading plus.
 */
private fun chatPlan(): ProtocolExecutionPlan =
    ProtocolExecutionPlan(
        method = "POST",
        path = CHAT_COMPLETIONS_PATH,
        primaryMediaType = JSON_MEDIA_TYPE,
        structuredSuffix = JSON_SUFFIX,
        requestTypeId = OpenIdentifier.of(CHAT_REQUEST_TYPE),
        successTypeId = OpenIdentifier.of(CHAT_RESPONSE_TYPE),
        errorTypeId = OpenIdentifier.of(CHAT_ERROR_TYPE),
        capabilities = emptySet(),
        bodySigningMode = SIGNING_NONE,
    )

/**
 * Returns one planning failure for [code].
 *
 * The message names the rule and does not include the request or a credential.
 */
private fun planningFailure(code: String): ProcessingResult.Failure {
    val message = planningMessage(code)
    val error =
        ModelInteractionError(
            code = code,
            category = planningCategory(code),
            phase = InteractionPhase.planning,
            message = message,
        )
    val diagnostic =
        Diagnostic(
            code = code,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.planning,
            message = message,
            path = planningPath(code),
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Returns the category for [code].
 *
 * An unsupported selection is outside the contract. A missing access field is
 * an incomplete request.
 */
private fun planningCategory(code: String): ErrorCategory {
    val selection =
        code == ModelInteractionErrorCodes.UNSUPPORTED_PROTOCOL ||
            code == ModelInteractionErrorCodes.UNSUPPORTED_TASK
    if (selection || code == ModelInteractionErrorCodes.UNSUPPORTED_MODE) {
        return ErrorCategory.unsupportedFeature
    }
    return ErrorCategory.invalidRequest
}

/**
 * Returns the developer message for [code].
 */
private fun planningMessage(code: String): String =
    when (code) {
        ModelInteractionErrorCodes.UNSUPPORTED_PROTOCOL -> "Protocol is not openai.chat.completions."
        ModelInteractionErrorCodes.UNSUPPORTED_TASK -> "Task type is not conversation.generate."
        ModelInteractionErrorCodes.UNSUPPORTED_MODE -> "Interaction mode is not unary or server_stream."
        ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT ->
            "Service access must include an absolute http(s) endpoint."
        else -> "Service access must include an authorization description."
    }

/**
 * Returns the field path for [code].
 */
private fun planningPath(code: String): String =
    when (code) {
        ModelInteractionErrorCodes.UNSUPPORTED_PROTOCOL -> "target.protocolId"
        ModelInteractionErrorCodes.UNSUPPORTED_TASK -> "task.descriptor.type"
        ModelInteractionErrorCodes.UNSUPPORTED_MODE -> "mode"
        ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT -> "serviceAccess.endpoint"
        else -> "serviceAccess.authorization"
    }

/** Protocol id this plan accepts. */
private const val CHAT_COMPLETIONS_PROTOCOL: String = "openai.chat.completions"

/** Task type this plan accepts. */
private const val CONVERSATION_GENERATE_TASK: String = "conversation.generate"

/** Operation path stored separately from the service endpoint. */
private const val CHAT_COMPLETIONS_PATH: String = "/chat/completions"

/** Media type both the encoder and the decoders must accept. */
private const val JSON_MEDIA_TYPE: String = "application/json"

/** Structured suffix stored without a leading plus. */
private const val JSON_SUFFIX: String = "json"

/** Signing mode that means the body is not signed. */
private const val SIGNING_NONE: String = "none"

/** Unencoded chat request port. */
private const val CHAT_REQUEST_TYPE: String = "protocol.openai.chat-request"

/** Decoded chat success port. */
private const val CHAT_RESPONSE_TYPE: String = "protocol.openai.chat-response"

/** Decoded error port. The generic JSON decoder publishes this id. */
private const val CHAT_ERROR_TYPE: String = "json.value"

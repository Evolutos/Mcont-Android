// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.TransportResponseMetadata

/**
 * Returns the classified failure for one chat-completions error body.
 *
 * 401 and an `invalid_api_key` code are authentication. 403 is permission.
 * 429 is rate limit. A content-policy code is content filter. A context-length
 * code is context length. 5xx is a model service failure. Status branches are
 * consulted before the body code. The service message is not copied, and this
 * function does not retry the call.
 */
fun parseOpenAiChatCompletionError(
    payload: ErasedRuntimeValue,
    metadata: TransportResponseMetadata,
): ModelInteractionError {
    val accepted = payload.typeId.value == CHAT_ERROR_TYPE || payload.typeId.value == JSON_VALUE_TYPE
    if (!accepted) {
        return serviceError(
            ModelInteractionErrorCodes.INVALID_ERROR_TYPE,
            ErrorCategory.protocol,
            "Payload is not a chat completion error value.",
        )
    }
    val error = errorObject(payload.value)
    if (error == null) {
        return serviceError(
            INVALID_ERROR_PAYLOAD,
            ErrorCategory.protocol,
            "Chat completion error payload is not usable.",
        )
    }
    return classify(metadata, error)
}

/**
 * Returns the nested error object, or the body when it is already that object.
 */
private fun errorObject(value: Any?): JsonValue.ObjectValue? {
    val body = value as? JsonValue.ObjectValue ?: return null
    val nested = body[ERROR]
    if (nested is JsonValue.ObjectValue) {
        return nested
    }
    // A present error member that is not an object is not a usable envelope.
    if (nested != null) {
        return null
    }
    return body
}

/**
 * Returns the branch selected by [metadata] and [error].
 *
 * 401, 403, and 429 stay with the status even when the body also names a policy.
 * A later branch runs only when those statuses are absent.
 */
private fun classify(
    metadata: TransportResponseMetadata,
    error: JsonValue.ObjectValue,
): ModelInteractionError {
    val status = metadata.statusCode
    val code = serviceText(error[CODE])
    val type = serviceText(error[TYPE])
    val policy = code in POLICY_CODES || type in POLICY_CODES
    val apiKey = code == ModelInteractionErrorCodes.INVALID_API_KEY || type == ModelInteractionErrorCodes.INVALID_API_KEY
    val context = code == CONTEXT_LENGTH_EXCEEDED || type == CONTEXT_LENGTH_EXCEEDED
    return when {
        status == UNAUTHORIZED ->
            serviceError(
                ModelInteractionErrorCodes.SERVICE_AUTHENTICATION_FAILED,
                ErrorCategory.authentication,
                "The service rejected the credential.",
            )
        status == FORBIDDEN ->
            serviceError(
                PERMISSION_DENIED,
                ErrorCategory.permission,
                "The service refused permission for this call.",
            )
        status == RATE_LIMITED ->
            serviceError(
                RATE_LIMITED_CODE,
                ErrorCategory.rateLimit,
                "The service rate limit rejected the call.",
            )
        apiKey ->
            serviceError(
                ModelInteractionErrorCodes.INVALID_API_KEY,
                ErrorCategory.authentication,
                "The service rejected the credential.",
            )
        policy ->
            serviceError(
                CONTENT_FILTERED,
                ErrorCategory.contentFilter,
                "The service content policy rejected the call.",
            )
        context ->
            serviceError(
                CONTEXT_LENGTH_EXCEEDED,
                ErrorCategory.contextLength,
                "The prompt is larger than the service allows.",
            )
        status != null && status >= SERVER_ERROR && status <= SERVER_ERROR_LAST ->
            serviceError(
                SERVICE_ERROR,
                ErrorCategory.modelService,
                "The service failed while handling the call.",
            )
        else ->
            serviceError(
                ModelInteractionErrorCodes.UNCLASSIFIED_SERVICE_ERROR,
                ErrorCategory.unknown,
                "No service-error branch classified the response.",
            )
    }
}

/**
 * Returns service code text, ignoring the service message.
 *
 * A string is kept. An integer number becomes its canonical decimal. Other
 * values are absent.
 */
private fun serviceText(value: JsonValue?): String? =
    when (value) {
        is JsonValue.StringValue -> value.value
        is JsonValue.NumberValue -> value.canonical.toLongOrNull()?.toString()
        else -> null
    }

/**
 * Returns one response-parsing failure.
 *
 * The message is fixed. It does not include the service message or a header.
 */
private fun serviceError(
    code: String,
    category: ErrorCategory,
    message: String,
): ModelInteractionError =
    ModelInteractionError(
        code = code,
        category = category,
        phase = InteractionPhase.responseParsing,
        message = message,
    )

/** Error body that this parser can read. */
private const val CHAT_ERROR_TYPE: String = "protocol.openai.chat-error"

/** Type id the JSON decoder uses for a decoded body. */
private const val JSON_VALUE_TYPE: String = "json.value"

/** Payload that is not a usable error object. */
private const val INVALID_ERROR_PAYLOAD: String = "invalid_error_payload"

/** Credential that is not allowed to perform the call. */
private const val PERMISSION_DENIED: String = "service_permission_denied"

/** Call rejected by the service rate limit. */
private const val RATE_LIMITED_CODE: String = "service_rate_limited"

/** Call rejected by a content policy. */
private const val CONTENT_FILTERED: String = "service_content_filtered"

/** Service failure reported with a 5xx status. */
private const val SERVICE_ERROR: String = "service_error"

/** Service code for a prompt that exceeds the context window. */
private const val CONTEXT_LENGTH_EXCEEDED: String = "context_length_exceeded"

private const val UNAUTHORIZED: Int = 401
private const val FORBIDDEN: Int = 403
private const val RATE_LIMITED: Int = 429
private const val SERVER_ERROR: Int = 500
private const val SERVER_ERROR_LAST: Int = 599

private const val ERROR: String = "error"
private const val CODE: String = "code"
private const val TYPE: String = "type"

/** Service codes and types that mean a content policy rejection. */
private val POLICY_CODES: Set<String> = setOf("content_filter", "content_policy_violation")

// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import java.util.Base64

/**
 * Returns OpenAI chat messages for [messages], using [artifacts] for images.
 *
 * A text-only turn keeps `content` as one string. A turn that names an image
 * writes `content` as text and `image_url` parts. Inline bytes become
 * `data:<mediaType>;base64,<payload>`. An absolute URI is copied and is not
 * fetched. A relative URI cannot be written. Tool calls stay raw argument text.
 */
fun mapOpenAiChatMessages(
    messages: List<TextMessage>,
    artifacts: List<ImageArtifact>,
): ProcessingResult<JsonValue> {
    // A repeated id would make one reference select more than one image.
    val seen = HashSet<OpenIdentifier>()
    var repeated = false
    for (artifact in artifacts) {
        if (!seen.add(artifact.id)) {
            repeated = true
        }
    }
    if (repeated) {
        return mappingFailure(
            ModelInteractionErrorCodes.DUPLICATE_ARTIFACT_ID,
            ErrorCategory.invalidRequest,
            "The request catalog contains a repeated image artifact id.",
        )
    }
    return mapAll(messages, artifacts)
}

/**
 * Returns every message, stopping at the first turn that cannot be written.
 */
private fun mapAll(
    messages: List<TextMessage>,
    artifacts: List<ImageArtifact>,
): ProcessingResult<JsonValue> {
    val mapped = ArrayList<JsonValue>(messages.size)
    for (message in messages) {
        // Order is the request order. A failed turn leaves no partial list.
        when (val one = mapOne(message, artifacts)) {
            is ProcessingResult.Failure -> return one
            is ProcessingResult.Success -> mapped.add(one.value)
        }
    }
    return ProcessingResult.Success(JsonValue.ArrayValue.of(mapped))
}

/**
 * Returns one wire message, or the first reason this turn cannot be sent.
 */
private fun mapOne(
    message: TextMessage,
    artifacts: List<ImageArtifact>,
): ProcessingResult<JsonValue> {
    val role = wireRole(message.role)
    if (role == null) {
        return mappingFailure(
            UNSUPPORTED_MESSAGE_ROLE,
            ErrorCategory.unsupportedFeature,
            "Message role ${message.role.value} is not supported by this chat protocol.",
        )
    }
    // The image is resolved before tool facts so a missing image fails on its own.
    return when (val image = imageUrl(message.artifactId, artifacts)) {
        is ProcessingResult.Failure -> image
        is ProcessingResult.Success -> withImage(role, message, image.value)
    }
}

/**
 * Returns the message after tool facts are accepted.
 */
private fun withImage(
    role: String,
    message: TextMessage,
    imageUrl: String?,
): ProcessingResult<JsonValue> =
    when (val extras = toolMembers(message)) {
        is ProcessingResult.Failure -> extras
        is ProcessingResult.Success ->
            ProcessingResult.Success(messageObject(role, message.text, imageUrl, extras.value))
    }

/**
 * Returns the `image_url` text for [id], or null when the turn has no image.
 *
 * Inline bytes are encoded here. An absolute URI is copied. A missing id and a
 * relative URI fail before a URL is returned.
 */
private fun imageUrl(
    id: OpenIdentifier?,
    artifacts: List<ImageArtifact>,
): ProcessingResult<String?> {
    val artifact = id?.let { wanted -> artifacts.firstOrNull { it.id == wanted } }
    val missing = id != null && artifact == null
    if (missing) {
        return mappingFailure(
            ModelInteractionErrorCodes.ARTIFACT_REFERENCE_NOT_FOUND,
            ErrorCategory.invalidRequest,
            "The referenced image artifact does not exist in the request catalog.",
        )
    }
    return when (artifact) {
        null -> ProcessingResult.Success(null)
        is ImageArtifact.Inline -> ProcessingResult.Success(dataUri(artifact.mediaType, artifact.bytes))
        is ImageArtifact.Uri ->
            if (artifact.uri is UriValue.Absolute) {
                ProcessingResult.Success(artifact.uri.value)
            } else {
                mappingFailure(
                    ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
                    ErrorCategory.unsupportedFeature,
                    "Image artifact source cannot be written as image_url.",
                )
            }
    }
}

/**
 * Returns the data URI for [bytes] using [mediaType] exactly as supplied.
 *
 * The payload is standard base64 without line breaks. The bytes are not fetched
 * and are not copied into the failure text.
 */
private fun dataUri(
    mediaType: String,
    bytes: ImmutableBytes,
): String {
    val payload = Base64.getEncoder().encodeToString(bytes.toByteArray())
    return "data:$mediaType;base64,$payload"
}

/**
 * Returns `tool_call_id` and `tool_calls` when they belong on [message].
 *
 * A tool result must name one call and must not request more calls. Function
 * calls belong only on an assistant turn. Argument text is not parsed.
 */
private fun toolMembers(message: TextMessage): ProcessingResult<List<Pair<String, JsonValue>>> {
    val role = message.role.value
    val calls = message.toolCalls
    val callId = message.toolCallId
    val toolResult = role == TOOL_ROLE
    val failure =
        when {
            toolResult && calls.isNotEmpty() ->
                mappingFailure(
                    ModelInteractionErrorCodes.UNEXPECTED_TOOL_CALL,
                    ErrorCategory.invalidRequest,
                    "A tool result must not request further function calls.",
                )
            toolResult && callId == null ->
                mappingFailure(
                    ModelInteractionErrorCodes.MISSING_TOOL_CALL_ID,
                    ErrorCategory.invalidRequest,
                    "A tool result must name toolCallId.",
                )
            !toolResult && callId != null ->
                mappingFailure(
                    ModelInteractionErrorCodes.UNEXPECTED_TOOL_CALL,
                    ErrorCategory.invalidRequest,
                    "Tool call facts are only valid on an assistant request or a tool result.",
                )
            role != ASSISTANT_ROLE && calls.isNotEmpty() ->
                mappingFailure(
                    ModelInteractionErrorCodes.UNEXPECTED_TOOL_CALL,
                    ErrorCategory.invalidRequest,
                    "Tool call facts are only valid on an assistant request or a tool result.",
                )
            else -> null
        }
    if (failure != null) {
        return failure
    }
    val pairs = ArrayList<Pair<String, JsonValue>>()
    if (callId != null) {
        pairs.add(TOOL_CALL_ID to JsonValue.StringValue(callId.value))
    }
    if (calls.isNotEmpty()) {
        val values =
            calls.map { call ->
                jsonObject(
                    "id" to JsonValue.StringValue(call.id.value),
                    TYPE to JsonValue.StringValue(FUNCTION_TYPE),
                    FUNCTION to
                        jsonObject(
                            "name" to JsonValue.StringValue(call.name.value),
                            ARGUMENTS to JsonValue.StringValue(call.arguments),
                        ),
                )
            }
        pairs.add(TOOL_CALLS to JsonValue.ArrayValue.of(values))
    }
    return ProcessingResult.Success(pairs)
}

/**
 * Returns one message object.
 *
 * Text-only content stays a string. An image uses ordered parts, with the text
 * part before `image_url`. An assistant turn that only requests calls writes
 * `content` as null.
 */
private fun messageObject(
    role: String,
    text: String,
    imageUrl: String?,
    extras: List<Pair<String, JsonValue>>,
): JsonValue {
    val callsOnly = imageUrl == null && text.isEmpty() && extras.any { pair -> pair.first == TOOL_CALLS }
    val content =
        if (imageUrl == null) {
            if (callsOnly) JsonValue.Null else JsonValue.StringValue(text)
        } else {
            JsonValue.ArrayValue.of(
                listOf(
                    jsonObject(TYPE to JsonValue.StringValue(TEXT_PART), TEXT to JsonValue.StringValue(text)),
                    jsonObject(
                        TYPE to JsonValue.StringValue(IMAGE_URL_PART),
                        IMAGE_URL to jsonObject(URL to JsonValue.StringValue(imageUrl)),
                    ),
                ),
            )
        }
    val members = ArrayList<Pair<String, JsonValue>>()
    members.add(ROLE to JsonValue.StringValue(role))
    members.add(CONTENT to content)
    members.addAll(extras)
    return JsonValue.ObjectValue.of(members)
}

/**
 * Returns the wire spelling for [role], or null when this protocol has none.
 */
private fun wireRole(role: OpenIdentifier): String? =
    when (role.value) {
        SYSTEM_ROLE -> "system"
        USER_ROLE -> "user"
        ASSISTANT_ROLE -> "assistant"
        TOOL_ROLE -> "tool"
        else -> null
    }

/**
 * Returns one adaptation failure whose message does not include image bytes.
 */
private fun mappingFailure(
    code: String,
    category: ErrorCategory,
    message: String,
): ProcessingResult.Failure =
    ProcessingResult.Failure(
        ModelInteractionError(
            code = code,
            category = category,
            phase = InteractionPhase.of(ADAPTATION_PHASE),
            message = message,
        ),
    )

/**
 * Returns an object whose members stay in [members] order.
 */
private fun jsonObject(vararg members: Pair<String, JsonValue>): JsonValue.ObjectValue = JsonValue.ObjectValue.of(members.toList())

/** Role this protocol cannot spell. */
private const val UNSUPPORTED_MESSAGE_ROLE: String = "unsupported_message_role"

/** Domain role that becomes `system`. */
private const val SYSTEM_ROLE: String = "message.system"

/** Domain role that becomes `user`. */
private const val USER_ROLE: String = "message.user"

/** Domain role that becomes `assistant`. */
private const val ASSISTANT_ROLE: String = "message.assistant"

/** Domain role that becomes `tool`. */
private const val TOOL_ROLE: String = "message.tool"

/** Stage that records a message the protocol cannot send. */
private const val ADAPTATION_PHASE: String = "protocol_adaptation"

private const val ROLE: String = "role"
private const val CONTENT: String = "content"
private const val TYPE: String = "type"
private const val TEXT: String = "text"
private const val TEXT_PART: String = "text"
private const val IMAGE_URL_PART: String = "image_url"
private const val IMAGE_URL: String = "image_url"
private const val URL: String = "url"
private const val TOOL_CALL_ID: String = "tool_call_id"
private const val TOOL_CALLS: String = "tool_calls"
private const val FUNCTION: String = "function"
private const val FUNCTION_TYPE: String = "function"
private const val ARGUMENTS: String = "arguments"

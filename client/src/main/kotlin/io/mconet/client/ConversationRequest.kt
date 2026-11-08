// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.ToolDeclaration
import io.mconet.core.domain.UriValue

/**
 * Returns the model request described by [input].
 *
 * The target and service access are the instances on [input]. Messages keep
 * their order and text. A short role becomes `message.system`, `message.user`,
 * `message.assistant`, or `message.tool`. Each message may reference one image,
 * and that image is stored in the task catalog. Tools are declarations only.
 * A missing tool list and an empty tool list both leave the task without tools.
 * This function does not call the runtime or send a request.
 *
 * @throws IllegalArgumentException when a message names more than one image,
 * an image source cannot be stored, or a tool call id is not an open identifier.
 */
fun conversationRequest(input: ConversationRequestInput): ModelRequest {
    // The catalog and the messages are built together so every image is referenced.
    val artifacts = mutableListOf<ImageArtifact>()
    val messages =
        input.messages.mapIndexed { index, message ->
            textMessage(message, index, artifacts)
        }
    return ModelRequest(
        target = input.target,
        task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of(CONVERSATION_TASK)),
                messages = messages,
                artifacts = artifacts,
                tools = toolDeclarations(input.tools),
            ),
        serviceAccess = input.serviceAccess,
    )
}

/**
 * Returns the domain turn for [message] and appends its image, when it has one.
 *
 * [index] is the position in the convenience input. It is part of the image id.
 */
private fun textMessage(
    message: ConversationMessage,
    index: Int,
    artifacts: MutableList<ImageArtifact>,
): TextMessage {
    // The domain turn has one image reference. Extra images are not dropped.
    val images = message.images
    require(images.size <= 1) {
        "A conversation message can reference one image."
    }
    val artifactId =
        if (images.isEmpty()) {
            null
        } else {
            val id = OpenIdentifier.of("image-$index-0")
            artifacts += artifact(id, images.single())
            id
        }
    return TextMessage(
        role = OpenIdentifier.of(roleId(message.role)),
        text = message.text,
        artifactId = artifactId,
        toolCallId = toolCallId(message.toolCallId),
        toolCalls = message.toolCalls,
    )
}

/**
 * Returns the domain identifier for a convenience [role].
 *
 * [role] is already one of the four short names.
 */
private fun roleId(role: String): String {
    // The prefix is the domain role vocabulary. The short name is the suffix.
    return "message.$role"
}

/**
 * Returns the call id, or null when [value] was omitted.
 *
 * The text is not trimmed. An illegal identifier is rejected without copying it.
 */
private fun toolCallId(value: String?): OpenIdentifier? {
    if (value == null) {
        return null
    }
    // parse keeps the original text when it is legal and returns null otherwise.
    return OpenIdentifier.parse(value) ?: throw IllegalArgumentException("The tool call id is not an open identifier.")
}

/**
 * Returns the catalog image for [image].
 *
 * Inline bytes keep their media type. A URI is stored as text and is not read.
 */
private fun artifact(
    id: OpenIdentifier,
    image: ConversationImage,
): ImageArtifact {
    // The convenience image already has exactly one source.
    val bytes = image.bytes
    if (bytes != null) {
        val mediaType = image.mediaType ?: throw IllegalArgumentException("Inline image bytes need a media type.")
        require(isImageMediaType(mediaType)) {
            "An inline image requires an image media type."
        }
        return ImageArtifact.Inline(id, bytes, mediaType)
    }
    val uri = image.uri ?: throw IllegalArgumentException("An image needs bytes or a uri, and not both.")
    val declaredType = image.mediaType
    if (declaredType != null) {
        require(isImageMediaType(declaredType)) {
            "A conversation image media type must be an image type."
        }
    }
    return ImageArtifact.Uri(id, readableImageUri(uri))
}

/**
 * Returns [value] when it is an absolute http(s) URI or a base64 image data URI.
 *
 * The returned text is [value]. A rejected URI is not copied into the failure.
 */
private fun readableImageUri(value: String): UriValue {
    // Relative text and userinfo cannot be stored as a readable image source.
    val parsed = UriValue.parse(value)
    val supported = parsed is UriValue.Absolute && (isDataImageUri(value) || isAbsoluteHttpWithoutUserInfo(value))
    require(supported) {
        "An image source must be inline bytes or an absolute http(s) or data image URI."
    }
    return parsed
}

/**
 * Returns the tool declarations for [tools].
 *
 * Null and an empty list both mean the task declares no functions.
 */
private fun toolDeclarations(tools: List<ConversationTool>?): List<ToolDeclaration> {
    if (tools.isNullOrEmpty()) {
        return emptyList()
    }
    // The implementation, when a tool has one, is not part of the declaration.
    return tools.map { tool ->
        ToolDeclaration(
            name = tool.name,
            parameters = tool.parameters,
            description = tool.description,
        )
    }
}

/**
 * Reports whether [mediaType] has type `image` and a non-empty subtype.
 *
 * Parameters after `;` are ignored. The type comparison is case-insensitive.
 */
private fun isImageMediaType(mediaType: String): Boolean {
    // A missing subtype is not an image type. Spaces around the type are ignored.
    val withoutParameters = mediaType.substringBefore(';').trim()
    val slash = withoutParameters.indexOf('/')
    if (slash <= 0 || slash == withoutParameters.lastIndex) {
        return false
    }
    val type = withoutParameters.substring(0, slash).trim()
    val subtype = withoutParameters.substring(slash + 1).trim()
    return subtype.isNotEmpty() && type.equals(IMAGE_TYPE, ignoreCase = true)
}

/**
 * Reports whether [text] is a `data:image` URI with a base64 marker.
 */
private fun isDataImageUri(text: String): Boolean {
    // The subtype sits between the image prefix and the base64 marker.
    if (!text.startsWith(DATA_IMAGE_PREFIX)) {
        return false
    }
    val markerAt = text.indexOf(BASE64_MARKER)
    if (markerAt < DATA_IMAGE_PREFIX.length) {
        return false
    }
    val subtype = text.substring(DATA_IMAGE_PREFIX.length, markerAt)
    return subtype.isNotEmpty() &&
        subtype.all { character ->
            character in 'A'..'Z' ||
                character in 'a'..'z' ||
                character in '0'..'9' ||
                character == '.' ||
                character == '+' ||
                character == '-'
        }
}

/**
 * Reports whether [text] is an absolute HTTP(S) URI whose authority has no userinfo.
 */
private fun isAbsoluteHttpWithoutUserInfo(text: String): Boolean {
    // Userinfo contains `@` and is not removed. The authority stops at the path.
    val match = HTTP_AUTHORITY.find(text) ?: return false
    val authority = match.groupValues[AUTHORITY_GROUP]
    return authority.isNotEmpty() && !authority.contains('@')
}

/** Task family stored on every convenience request. */
private const val CONVERSATION_TASK: String = "conversation.generate"

/** Top-level media type required for an image. */
private const val IMAGE_TYPE: String = "image"

/** Prefix of a data URI that declares an image. */
private const val DATA_IMAGE_PREFIX: String = "data:image/"

/** Marker that separates an image subtype from a base64 payload. */
private const val BASE64_MARKER: String = ";base64,"

/** Capture group that holds the authority of an absolute HTTP(S) URI. */
private const val AUTHORITY_GROUP: Int = 1

/**
 * Absolute HTTP or HTTPS prefix and the authority that follows it.
 */
private val HTTP_AUTHORITY: Regex = Regex("^https?://([^/?#]+)", RegexOption.IGNORE_CASE)

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue

/**
 * Copies one model request and checks its message and image structure.
 *
 * The copy keeps the caller's [ModelRequest.target], [ModelRequest.task], and
 * [ModelRequest.serviceAccess] instances. Text is not trimmed, and neither the
 * protocol id nor the task type is compared with an allowlist. A request that
 * fails the structural checks returns one [ProcessingResult.Failure] and does
 * not read a credential or send a request.
 *
 * The checks, in order, are unique artifact ids, a readable image source for
 * each artifact, a catalog match for every message artifact reference, and a
 * reference for every artifact.
 */
fun normalizeInteractionRequest(request: ModelRequest): ProcessingResult<ModelRequest> {
    // The task is the structure being checked. Its type is not a reason to reject.
    val task = request.task
    val duplicate = duplicateArtifact(task.artifacts)
    if (duplicate != null) {
        return duplicate
    }
    val source = unsupportedArtifactSource(task.artifacts)
    if (source != null) {
        return source
    }
    val missingReference = missingArtifactReference(task.messages, task.artifacts)
    if (missingReference != null) {
        return missingReference
    }
    val unreferenced = unreferencedArtifact(task.artifacts, artifactIdsReferencedBy(task.messages))
    if (unreferenced != null) {
        return unreferenced
    }

    // copy keeps the nested target and task. Protocol and task type stay as supplied.
    return ProcessingResult.Success(request.copy())
}

/**
 * Returns the first duplicate artifact id, or `null` when every id is unique.
 */
private fun duplicateArtifact(artifacts: List<ImageArtifact>): ProcessingResult<ModelRequest>? {
    // Presence of an id means an earlier artifact already used it. The failure names this later index.
    val seenIds = HashSet<String>()
    for ((index, artifact) in artifacts.withIndex()) {
        val id = artifact.id.value
        if (!seenIds.add(id)) {
            return structuralFailure(
                ModelInteractionErrorCodes.DUPLICATE_ARTIFACT_ID,
                ErrorCategory.invalidRequest,
                "Artifact identifiers must be unique in one request.",
                "task.artifacts[$index].id",
            )
        }
    }
    return null
}

/**
 * Returns the first artifact whose source cannot be read, or `null`.
 *
 * An inline artifact must declare an image media type. A URI artifact must be
 * an absolute `http` or `https` URI without userinfo, or a `data:image`
 * URI that carries a base64 marker. The URI text is not copied into the failure.
 */
private fun unsupportedArtifactSource(artifacts: List<ImageArtifact>): ProcessingResult<ModelRequest>? {
    // Stop at the first unusable source so a later reference check cannot hide it.
    for ((index, artifact) in artifacts.withIndex()) {
        when (artifact) {
            is ImageArtifact.Inline -> {
                if (!isImageMediaType(artifact.mediaType)) {
                    return structuralFailure(
                        ModelInteractionErrorCodes.UNSUPPORTED_MESSAGE_CONTENT,
                        ErrorCategory.unsupportedFeature,
                        "An inline image requires an image media type.",
                        "task.artifacts[$index].mediaType",
                    )
                }
            }
            is ImageArtifact.Uri -> {
                // A relative URI has no base here. HTTP userinfo and non-image data URIs are also unreadable.
                val supported =
                    artifact.uri is UriValue.Absolute &&
                        (isDataImageUri(artifact.uri.value) || isAbsoluteHttpWithoutUserInfo(artifact.uri.value))
                if (!supported) {
                    return structuralFailure(
                        ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
                        ErrorCategory.unsupportedFeature,
                        "An image source must be inline bytes or an absolute http(s) or data image URI.",
                        "task.artifacts[$index].uri",
                    )
                }
            }
        }
    }
    return null
}

/**
 * Returns the first message whose artifact reference is absent from [artifacts].
 *
 * A message without an artifact reference is skipped. Role and message text are
 * not rewritten, and this check does not run when an earlier source check failed.
 */
private fun missingArtifactReference(
    messages: List<TextMessage>,
    artifacts: List<ImageArtifact>,
): ProcessingResult<ModelRequest>? {
    // Exact identifier text is the catalog key. A missing id fails before the unreferenced check.
    val available = artifacts.map { artifact -> artifact.id.value }.toHashSet()
    for ((index, message) in messages.withIndex()) {
        val artifactId = message.artifactId ?: continue
        if (artifactId.value !in available) {
            return structuralFailure(
                ModelInteractionErrorCodes.ARTIFACT_REFERENCE_NOT_FOUND,
                ErrorCategory.invalidRequest,
                "The message references an artifact that is not in the request.",
                "task.messages[$index].artifactId",
            )
        }
    }
    return null
}

/**
 * Returns the artifact ids named by [messages].
 *
 * Messages that do not name an artifact contribute nothing. The result is used
 * only after [missingArtifactReference] has accepted every reference.
 */
private fun artifactIdsReferencedBy(messages: List<TextMessage>): Set<String> {
    // The set records use. It does not resolve a second catalog or fetch a URI.
    val referenced = LinkedHashSet<String>()
    for (message in messages) {
        val artifactId = message.artifactId ?: continue
        referenced.add(artifactId.value)
    }
    return referenced
}

/**
 * Returns the first artifact that no message names, or `null`.
 */
private fun unreferencedArtifact(
    artifacts: List<ImageArtifact>,
    referenced: Set<String>,
): ProcessingResult<ModelRequest>? {
    // An image that no message names would be dropped. Fail it instead of omitting it.
    for ((index, artifact) in artifacts.withIndex()) {
        if (artifact.id.value !in referenced) {
            return structuralFailure(
                ModelInteractionErrorCodes.UNREFERENCED_ARTIFACT,
                ErrorCategory.invalidRequest,
                "Each image artifact must be referenced by a message.",
                "task.artifacts[$index]",
            )
        }
    }
    return null
}

/**
 * Reports whether [mediaType] has type `image` and a non-empty subtype.
 *
 * Parameters after `;` are ignored. The type comparison is case-insensitive.
 */
private fun isImageMediaType(mediaType: String): Boolean {
    // Parameters do not change the type. A missing subtype is not an image type.
    val withoutParameters = mediaType.substringBefore(';').trim()
    val slash = withoutParameters.indexOf('/')
    if (slash <= 0 || slash == withoutParameters.lastIndex) {
        return false
    }
    val type = withoutParameters.substring(0, slash).trim()
    val subtype = withoutParameters.substring(slash + 1).trim()
    return subtype.isNotEmpty() && type.equals(IMAGE_MEDIA_TYPE, ignoreCase = true)
}

/**
 * Reports whether [text] is a `data:image` URI with a base64 marker.
 *
 * The marker must follow the image subtype. The payload itself is not decoded.
 */
private fun isDataImageUri(text: String): Boolean {
    // The data scheme and image type are required before the base64 marker.
    if (!text.startsWith(DATA_IMAGE_PREFIX)) {
        return false
    }
    val markerAt = text.indexOf(BASE64_MARKER)
    if (markerAt < DATA_IMAGE_PREFIX.length) {
        return false
    }
    val subtype = text.substring(DATA_IMAGE_PREFIX.length, markerAt)
    // The subtype token is ASCII, matching the characters accepted before a base64 marker.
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
    // The authority ends at the path, query, or fragment. Userinfo contains `@`.
    val match = HTTP_AUTHORITY.find(text) ?: return false
    val authority = match.groupValues[AUTHORITY_GROUP]
    return authority.isNotEmpty() && !authority.contains('@')
}

/**
 * Returns one validation failure and a diagnostic that names [path].
 *
 * The message is stable and does not include URI text, image bytes, or a credential.
 */
private fun structuralFailure(
    code: String,
    category: ErrorCategory,
    message: String,
    path: String,
): ProcessingResult<ModelRequest> {
    // The same facts are stored on the error and on the diagnostic. No source text is added.
    val error =
        ModelInteractionError(
            code = code,
            category = category,
            phase = InteractionPhase.validation,
            message = message,
        )
    val diagnostic =
        Diagnostic(
            code = code,
            severity = Diagnostic.Severity.Error,
            phase = InteractionPhase.validation,
            message = message,
            path = path,
        )
    return ProcessingResult.Failure(error, listOf(diagnostic))
}

/**
 * Top-level media type required for an inline image.
 */
private const val IMAGE_MEDIA_TYPE: String = "image"

/**
 * Prefix of a data URI that declares an image.
 */
private const val DATA_IMAGE_PREFIX: String = "data:image/"

/**
 * Marker that separates an image subtype from a base64 payload.
 */
private const val BASE64_MARKER: String = ";base64,"

/**
 * Capture group that holds the authority of an absolute HTTP(S) URI.
 */
private const val AUTHORITY_GROUP: Int = 1

/**
 * Absolute HTTP or HTTPS prefix and the authority that follows it.
 *
 * The authority capture stops at the path, query, or fragment. Scheme case is ignored.
 */
private val HTTP_AUTHORITY: Regex = Regex("^https?://([^/?#]+)", RegexOption.IGNORE_CASE)

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.DEFAULT_MAX_IMAGE_BYTES
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.imageMediaTypeFromSignature
import io.mconet.core.spi.ImageSourceReader
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.io.encoding.Base64

/**
 * Copies every request image into inline bytes before a credential is read.
 *
 * An empty catalog returns [request] itself and does not call [reader]. Inline
 * bytes are copied. A `data:image` URI is decoded in process. An absolute
 * http(s) URI is read through [reader], which receives the URI and
 * [maxImageBytes] and does not receive model headers or an authorization.
 * The first unreadable image stops the catalog. [maxImageBytes] defaults to
 * [DEFAULT_MAX_IMAGE_BYTES] at the client configuration; this function uses
 * the ceiling it is given.
 *
 * @throws ModelInteractionException when an image cannot be stored.
 * @throws CancellationException when the caller is already cancelled.
 */
internal suspend fun materializeImageArtifacts(
    request: ModelRequest,
    reader: ImageSourceReader?,
    maxImageBytes: Long,
): ModelRequest {
    // A text-only request has nothing to fetch and keeps the planned instance.
    val artifacts = request.task.artifacts
    if (artifacts.isEmpty()) {
        return request
    }
    val inline = ArrayList<ImageArtifact>(artifacts.size)
    for (artifact in artifacts) {
        // Cancellation between images stops before the next read or decode.
        coroutineContext.ensureActive()
        inline += readArtifact(artifact, reader, maxImageBytes)
    }
    // Message references stay valid because each inline copy keeps its id.
    val task =
        request.task.let { source ->
            ConversationTask(
                source.descriptor,
                source.messages,
                inline,
                source.tools,
                source.parameters,
            )
        }
    return request.copy(task = task)
}

/**
 * Copies or reads one catalog image.
 *
 * The original artifact is not returned for a URI. A failure does not continue
 * to the next catalog entry.
 */
private suspend fun readArtifact(
    artifact: ImageArtifact,
    reader: ImageSourceReader?,
    maxImageBytes: Long,
): ImageArtifact.Inline {
    // Inline bytes stay local. A URI is either decoded or fetched.
    return when (artifact) {
        is ImageArtifact.Inline -> copyInline(artifact, maxImageBytes)
        is ImageArtifact.Uri -> readUri(artifact, reader, maxImageBytes)
    }
}

/**
 * Copies [artifact] when it is within [maxImageBytes].
 */
private fun copyInline(
    artifact: ImageArtifact.Inline,
    maxImageBytes: Long,
): ImageArtifact.Inline {
    // The ceiling is inclusive. A larger snapshot is not copied into the body.
    if (artifact.bytes.size.toLong() > maxImageBytes) {
        throw imageFailure(
            ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE,
            "Inline image exceeds the byte limit.",
            transport = false,
        )
    }
    // A new snapshot keeps a later change to the caller's array out of the body.
    val copied = ImmutableBytes.copyOf(artifact.bytes.toByteArray())
    return ImageArtifact.Inline(artifact.id, copied, artifact.mediaType)
}

/**
 * Decodes a data URI or reads an http(s) URI.
 */
private suspend fun readUri(
    artifact: ImageArtifact.Uri,
    reader: ImageSourceReader?,
    maxImageBytes: Long,
): ImageArtifact.Inline {
    val text = artifact.uri.value
    // A data URI never leaves the process and never uses the image reader.
    if (text.startsWith(DATA_IMAGE_PREFIX, ignoreCase = true)) {
        return decodeDataImage(artifact, text, maxImageBytes)
    }
    // Only http(s) reaches the reader. The structural check already rejected other schemes.
    if (!isRemoteHttp(text)) {
        throw imageFailure(
            ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
            "Image artifact source cannot be read.",
            transport = false,
        )
    }
    return readRemote(artifact, text, reader, maxImageBytes)
}

/**
 * Reads [text] through [reader] and stores an inline image.
 *
 * A missing reader fails before any credential read. A thrown cancellation is
 * not rewritten. Any other reader failure is an unreadable source.
 */
private suspend fun readRemote(
    artifact: ImageArtifact.Uri,
    text: String,
    reader: ImageSourceReader?,
    maxImageBytes: Long,
): ImageArtifact.Inline {
    // The reader is the only HTTP path. Its absence is a missing component.
    val sourceReader =
        reader ?: throw imageFailure(
            ModelInteractionErrorCodes.COMPONENT_NOT_FOUND,
            "No image source reader is available.",
            transport = false,
            missingComponent = true,
        )
    val response =
        try {
            sourceReader.read(text, maxImageBytes)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: ModelInteractionException) {
            throw failed
        } catch (_: Exception) {
            throw imageFailure(
                ModelInteractionErrorCodes.ARTIFACT_SOURCE_UNREADABLE,
                "Image URI could not be fetched.",
                transport = true,
            )
        }
    // A redirect must stay on http(s) without userinfo. The URI is not repeated.
    if (response.finalUri.isNotEmpty() && !isFetchableHttp(response.finalUri)) {
        throw imageFailure(
            ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
            "Image URI must be http(s) without userinfo.",
            transport = false,
        )
    }
    if (response.bytes.size.toLong() > maxImageBytes) {
        throw imageFailure(
            ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE,
            "Image URI exceeds the byte limit.",
            transport = false,
        )
    }
    val mediaType = remoteMediaType(response.contentType, response.bytes)
    return ImageArtifact.Inline(artifact.id, ImmutableBytes.copyOf(response.bytes.toByteArray()), mediaType)
}

/**
 * Returns the media type for a fetched image.
 *
 * A present Content-Type must already be an image type. A missing Content-Type
 * uses a recognized signature. There is no separate caller type on a URI artifact.
 */
private fun remoteMediaType(
    contentType: String?,
    bytes: ImmutableBytes,
): String {
    // A non-image header cannot be replaced by the signature or a caller label.
    if (contentType != null) {
        return imageTypeWithoutParameters(contentType)
            ?: throw imageFailure(
                ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
                "Image response Content-Type is not an image media type.",
                transport = false,
            )
    }
    // The signature is used only when the source omitted Content-Type.
    return imageMediaTypeFromSignature(bytes)
        ?: throw imageFailure(
            ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
            "Image response has no image media type.",
            transport = false,
        )
}

/**
 * Decodes a `data:image/...;base64,` payload into an inline image.
 *
 * The payload must be standard base64 with a length that is a multiple of four
 * and with no whitespace. The declared image type is kept.
 */
private fun decodeDataImage(
    artifact: ImageArtifact.Uri,
    text: String,
    maxImageBytes: Long,
): ImageArtifact.Inline {
    val markerAt = text.indexOf(BASE64_MARKER, ignoreCase = true)
    val payload = if (markerAt < 0) "" else text.substring(markerAt + BASE64_MARKER.length)
    // A truncated group or whitespace is not decoded as an empty image.
    val malformed =
        markerAt < DATA_IMAGE_PREFIX.length ||
            payload.isEmpty() ||
            payload.length % 4 != 0 ||
            payload.any { character -> character.isWhitespace() }
    if (malformed) {
        throw imageFailure(
            ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
            "Image data URI could not be decoded.",
            transport = false,
        )
    }
    val bytes =
        try {
            Base64.Default.decode(payload)
        } catch (_: IllegalArgumentException) {
            throw imageFailure(
                ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
                "Image data URI could not be decoded.",
                transport = false,
            )
        }
    if (bytes.size.toLong() > maxImageBytes) {
        throw imageFailure(
            ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE,
            "Image data URI exceeds the byte limit.",
            transport = false,
        )
    }
    val declared = text.substring(DATA_SCHEME_PREFIX.length, markerAt)
    val mediaType =
        imageTypeWithoutParameters(declared)
            ?: throw imageFailure(
                ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
                "Image data URI has no image media type.",
                transport = false,
            )
    return ImageArtifact.Inline(artifact.id, ImmutableBytes.copyOf(bytes), mediaType)
}

/**
 * Returns the image type without parameters, or null when [value] is not one.
 */
private fun imageTypeWithoutParameters(value: String): String? {
    // Parameters do not change the type. A missing subtype is not an image type.
    val withoutParameters = value.substringBefore(';').trim()
    val slash = withoutParameters.indexOf('/')
    if (slash <= 0 || slash == withoutParameters.lastIndex) {
        return null
    }
    val type = withoutParameters.substring(0, slash).trim()
    val subtype = withoutParameters.substring(slash + 1).trim()
    if (subtype.isEmpty() || !type.equals(IMAGE_TYPE, ignoreCase = true)) {
        return null
    }
    return "$IMAGE_TYPE/$subtype"
}

/**
 * Returns whether [text] uses the http or https scheme.
 */
private fun isRemoteHttp(text: String): Boolean {
    // The scheme is compared without changing the URI that the reader receives.
    val scheme = text.substringBefore(':', missingDelimiterValue = "").lowercase()
    return scheme == HTTP_SCHEME || scheme == HTTPS_SCHEME
}

/**
 * Returns whether [text] is absolute http(s) without userinfo.
 */
private fun isFetchableHttp(text: String): Boolean {
    // Userinfo would carry a credential the image read must not send or follow.
    if (!isRemoteHttp(text) || !text.contains(SCHEME_SEPARATOR)) {
        return false
    }
    val authority = text.substringAfter(SCHEME_SEPARATOR).substringBefore('/')
    return authority.isNotEmpty() && !authority.contains('@')
}

/**
 * Returns one image failure whose message does not contain the URI or the bytes.
 */
private fun imageFailure(
    code: String,
    message: String,
    transport: Boolean,
    missingComponent: Boolean = false,
): ModelInteractionException {
    // A fetch failure is transport. A missing reader is resolution. The rest is validation.
    val phase =
        when {
            transport -> InteractionPhase.transport
            missingComponent -> InteractionPhase.resolution
            else -> InteractionPhase.validation
        }
    val category =
        when {
            transport -> ErrorCategory.network
            missingComponent -> ErrorCategory.invalidComponentConfiguration
            else -> ErrorCategory.invalidRequest
        }
    return ModelInteractionException(
        ModelInteractionError(
            code = code,
            category = category,
            phase = phase,
            message = message,
        ),
    )
}

/** `data:` scheme prefix used to separate the declared type. */
private const val DATA_SCHEME_PREFIX: String = "data:"

/** Required data-image prefix. */
private const val DATA_IMAGE_PREFIX: String = "data:image/"

/** Base64 marker that ends the data-URI header. */
private const val BASE64_MARKER: String = ";base64,"

/** Image type token stored without parameters. */
private const val IMAGE_TYPE: String = "image"

/** HTTP scheme. */
private const val HTTP_SCHEME: String = "http"

/** HTTPS scheme. */
private const val HTTPS_SCHEME: String = "https"

/** Separator between a scheme and its authority. */
private const val SCHEME_SEPARATOR: String = "://"

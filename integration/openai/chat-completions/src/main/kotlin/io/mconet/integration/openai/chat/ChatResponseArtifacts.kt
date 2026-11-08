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
import io.mconet.core.domain.UriValue
import io.mconet.core.domain.imageMediaTypeFromSignature
import kotlin.io.encoding.Base64

/**
 * Returns response images in wire order.
 *
 * A data URI becomes inline bytes. A declared image media type is kept; any
 * other declared type is replaced by a recognized signature. An absolute http
 * or https URL is stored and is not downloaded. Any other URL, an invalid
 * base64 payload, or a choice with neither text nor an image fails.
 */
internal fun chatResponseArtifacts(body: JsonValue.ObjectValue): ProcessingResult<List<ImageArtifact>> {
    val choices = body[CHOICES] as? JsonValue.ArrayValue ?: return ProcessingResult.Success(emptyList())
    val artifacts = ArrayList<ImageArtifact>()
    var failure: ProcessingResult.Failure? = null
    for (choice in choices.values) {
        // Array order is the wire order. A failed choice adds no later image.
        when (val added = choiceArtifacts(choice)) {
            is ProcessingResult.Failure -> failure = added
            is ProcessingResult.Success -> artifacts.addAll(added.value)
        }
        if (failure != null) {
            return failure
        }
    }
    return ProcessingResult.Success(artifacts)
}

/**
 * Returns the images in one choice, or a failure when the choice has none and no text.
 */
private fun choiceArtifacts(value: JsonValue): ProcessingResult<List<ImageArtifact>> {
    val choice = value as? JsonValue.ObjectValue
    val message = choice?.get(MESSAGE) as? JsonValue.ObjectValue
    val index = (choice?.get(INDEX) as? JsonValue.NumberValue)?.canonical?.toLongOrNull()
    if (choice == null || message == null || index == null) {
        return imageFailure()
    }
    val content = message[CONTENT]
    if (content !is JsonValue.ArrayValue) {
        return ProcessingResult.Success(emptyList())
    }
    return partArtifacts(content, index)
}

/**
 * Returns image parts in [content], using [index] in each artifact id.
 */
private fun partArtifacts(
    content: JsonValue.ArrayValue,
    index: Long,
): ProcessingResult<List<ImageArtifact>> {
    val artifacts = ArrayList<ImageArtifact>()
    var sawText = false
    var failure: ProcessingResult.Failure? = null
    for ((partIndex, part) in content.values.withIndex()) {
        val recovered = recoverPart(part, index, partIndex)
        when (recovered) {
            is PartRecovery.Text -> sawText = true
            is PartRecovery.Image -> artifacts.add(recovered.artifact)
            is PartRecovery.Rejected -> failure = recovered.failure
        }
        if (failure != null) {
            return failure
        }
    }
    if (!sawText && artifacts.isEmpty()) {
        return imageFailure()
    }
    return ProcessingResult.Success(artifacts)
}

/**
 * Returns the text or image recovered from one content part.
 */
private fun recoverPart(
    part: JsonValue,
    index: Long,
    partIndex: Int,
): PartRecovery {
    val objectPart = part as? JsonValue.ObjectValue ?: return PartRecovery.Rejected(imageFailure())
    val type = (objectPart[TYPE] as? JsonValue.StringValue)?.value
    if (type == TEXT_PART) {
        return PartRecovery.Text
    }
    if (type != IMAGE_URL_PART) {
        return PartRecovery.Rejected(imageFailure())
    }
    val url = ((objectPart[IMAGE_URL] as? JsonValue.ObjectValue)?.get(URL) as? JsonValue.StringValue)?.value
    if (url == null) {
        return PartRecovery.Rejected(imageFailure())
    }
    val id = OpenIdentifier.of("choice-$index-image-$partIndex")
    return when (val image = imageForUrl(url, id)) {
        is ProcessingResult.Failure -> PartRecovery.Rejected(image)
        is ProcessingResult.Success -> PartRecovery.Image(image.value)
    }
}

/**
 * Returns the artifact for [url].
 *
 * Data URIs are decoded. Absolute http and https URLs are stored unchanged.
 */
private fun imageForUrl(
    url: String,
    id: OpenIdentifier,
): ProcessingResult<ImageArtifact> {
    if (url.startsWith(DATA_PREFIX)) {
        return inlineDataImage(url, id)
    }
    return httpImage(url, id)
}

/**
 * Returns inline bytes for a base64 data URI.
 *
 * The payload length must be a multiple of four and must not contain
 * whitespace. The URL is not copied into the failure.
 */
private fun inlineDataImage(
    url: String,
    id: OpenIdentifier,
): ProcessingResult<ImageArtifact> {
    val comma = url.indexOf(',')
    val header = if (comma > DATA_PREFIX.length) url.substring(DATA_PREFIX.length, comma) else ""
    val payload = if (comma >= 0) url.substring(comma + 1) else ""
    val base64 = header.endsWith(BASE64_MARKER)
    val aligned = payload.length % BASE64_GROUP == 0 && payload.none { character -> character.isWhitespace() }
    if (!base64 || !aligned) {
        return imageFailure()
    }
    val bytes =
        try {
            Base64.decode(payload)
        } catch (_: IllegalArgumentException) {
            return imageFailure()
        }
    val declared = header.removeSuffix(BASE64_MARKER)
    val mediaType =
        if (declared.startsWith(IMAGE_PREFIX)) {
            declared
        } else {
            imageMediaTypeFromSignature(ImmutableBytes.copyOf(bytes))
        }
    if (mediaType == null) {
        return imageFailure()
    }
    return ProcessingResult.Success(
        ImageArtifact.Inline(
            id = id,
            bytes = ImmutableBytes.copyOf(bytes),
            mediaType = mediaType,
        ),
    )
}

/**
 * Returns a URI artifact when [url] is absolute http or https.
 */
private fun httpImage(
    url: String,
    id: OpenIdentifier,
): ProcessingResult<ImageArtifact> {
    val uri = UriValue.parse(url)
    val scheme = uri?.value?.substringBefore(':')
    val http = scheme.equals(HTTP_SCHEME, ignoreCase = true) || scheme.equals(HTTPS_SCHEME, ignoreCase = true)
    if (uri is UriValue.Absolute && http) {
        return ProcessingResult.Success(ImageArtifact.Uri(id = id, uri = uri))
    }
    return imageFailure()
}

/**
 * Returns the image-content failure.
 *
 * The message does not include the URL or the payload.
 */
private fun imageFailure(): ProcessingResult.Failure =
    ProcessingResult.Failure(
        ModelInteractionError(
            code = ModelInteractionErrorCodes.INVALID_IMAGE_CONTENT,
            category = ErrorCategory.protocol,
            phase = InteractionPhase.responseParsing,
            message = "Response image content must be a data URI or an absolute http(s) URL.",
        ),
    )

/**
 * One content part after image recovery.
 */
private sealed interface PartRecovery {
    /** A text part, which contributes no artifact. */
    data object Text : PartRecovery

    /** An image that can be stored. */
    class Image(
        val artifact: ImageArtifact,
    ) : PartRecovery

    /** A part that cannot be stored. */
    class Rejected(
        val failure: ProcessingResult.Failure,
    ) : PartRecovery
}

private const val CHOICES: String = "choices"
private const val INDEX: String = "index"
private const val MESSAGE: String = "message"
private const val CONTENT: String = "content"
private const val TYPE: String = "type"
private const val TEXT_PART: String = "text"
private const val IMAGE_URL_PART: String = "image_url"
private const val IMAGE_URL: String = "image_url"
private const val URL: String = "url"
private const val DATA_PREFIX: String = "data:"
private const val BASE64_MARKER: String = ";base64"
private const val IMAGE_PREFIX: String = "image/"
private const val HTTP_SCHEME: String = "http"
private const val HTTPS_SCHEME: String = "https"
private const val BASE64_GROUP: Int = 4

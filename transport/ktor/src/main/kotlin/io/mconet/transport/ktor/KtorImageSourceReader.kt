// Copyright © 2026 Mcont.

package io.mconet.transport.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readBuffer
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.ImageSourceReader
import io.mconet.core.spi.ImageSourceResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.io.readByteArray
import java.net.URI

/**
 * Reads one image with GET and follows redirects itself.
 *
 * The client shares an engine with model calls but does not use their
 * configuration. No Authorization, Cookie, or caller header is attached.
 * Each next URL is checked before it is requested, so a redirect cannot send
 * userinfo. This reader does not recognize an image signature.
 *
 * @param engine engine that performs the image call.
 */
class KtorImageSourceReader(
    engine: HttpClientEngine,
) : ImageSourceReader {
    /**
     * Reads images through the engine owned by [transport].
     *
     * Closing [transport] closes that engine. This reader does not close it.
     */
    constructor(transport: KtorHttpTransport) : this(transport.imageEngine())

    private val httpClient: HttpClient =
        HttpClient(engine) {
            // Redirects are followed only after the next URL is checked.
            followRedirects = false
        }

    /**
     * Returns the bytes, raw content type, and final URL for [uri].
     *
     * [maxBytes] is the ceiling. A declared or actual body past that ceiling
     * is not returned. A redirect whose target is not http(s) without userinfo
     * is not requested.
     */
    override suspend fun read(
        uri: String,
        maxBytes: Long,
    ): ImageSourceResponse {
        require(maxBytes > 0L) {
            "The image byte limit must be a positive safe integer."
        }
        var current = uri
        var remainingRedirects = MAX_IMAGE_REDIRECTS
        while (true) {
            if (!isFetchableImageUrl(current)) {
                throw imageUriRejected()
            }
            val response = httpClient.get(current)
            val location = redirectLocation(response)
            if (location != null && remainingRedirects > 0) {
                response.call.cancel()
                current = URI(current).resolve(location).toString()
                remainingRedirects -= 1
                continue
            }
            return completedImage(response, maxBytes, location != null)
        }
    }
}

/**
 * Returns the image body when [response] is the final hop.
 *
 * A leftover redirect is a failed read. The final URL is checked again
 * because the engine may normalize it. The content type is copied raw.
 */
private suspend fun completedImage(
    response: HttpResponse,
    maxBytes: Long,
    redirectLeft: Boolean,
): ImageSourceResponse {
    if (redirectLeft || response.status.value !in HTTP_SUCCESS_START..HTTP_SUCCESS_END) {
        response.call.cancel()
        throw imageUnreadable()
    }
    val finalUri =
        response.call.request.url
            .toString()
    if (!isFetchableImageUrl(finalUri)) {
        response.call.cancel()
        throw imageUriRejected()
    }
    rejectOversizedLength(response, maxBytes)
    return ImageSourceResponse(
        bytes = readImageBody(response, maxBytes),
        contentType = response.headers.getAll(HttpHeaders.ContentType)?.firstOrNull(),
        finalUri = finalUri,
    )
}

/**
 * Returns a redirect target, or null when [response] is not a redirect.
 */
private fun redirectLocation(response: HttpResponse): String? {
    val status = response.status.value
    if (status !in HTTP_REDIRECT_START..HTTP_REDIRECT_END) {
        return null
    }
    return response.headers[HttpHeaders.Location]
}

/**
 * Stops before the body when Content-Length is already past [maxBytes].
 *
 * A missing or unreadable length does not raise this failure. The message
 * does not include the length.
 */
private fun rejectOversizedLength(
    response: HttpResponse,
    maxBytes: Long,
) {
    val declared = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
    if (declared != null && declared > maxBytes) {
        response.call.cancel()
        throw imageTooLarge()
    }
}

/**
 * Reads at most [maxBytes] from [response].
 *
 * The byte past the ceiling is not copied. The call is cancelled and the
 * failure does not include the body.
 */
private suspend fun readImageBody(
    response: HttpResponse,
    maxBytes: Long,
): ImmutableBytes {
    val channel = response.bodyAsChannel()
    val accepted = channel.readBuffer(maxBytes)
    if (!channel.exhausted()) {
        throw cancelOversizedImage(response, channel)
    }
    return ImmutableBytes.copyOf(accepted.readByteArray())
}

/**
 * Cancels [response] because [channel] still has unread image bytes.
 */
private fun cancelOversizedImage(
    response: HttpResponse,
    channel: ByteReadChannel,
): ModelInteractionException {
    val failure = imageTooLarge()
    channel.cancel(failure)
    response.call.cancel(CancellationException(failure.message))
    return failure
}

/**
 * Accepts an absolute http or https URL that has no userinfo.
 *
 * The check is used for the original URI and for every redirect target.
 * A URL that does not parse is rejected.
 */
private fun isFetchableImageUrl(value: String): Boolean {
    val parsed =
        try {
            URI(value)
        } catch (_: java.net.URISyntaxException) {
            return false
        }
    val scheme = parsed.scheme
    val http = scheme != null && scheme.equals("http", ignoreCase = true)
    val https = scheme != null && scheme.equals("https", ignoreCase = true)
    return (http || https) && parsed.userInfo == null && !parsed.host.isNullOrEmpty()
}

/**
 * Returns the failure for a URL that is not a usable image source.
 *
 * The message does not include the URL, so userinfo cannot leak through it.
 */
private fun imageUriRejected(): ModelInteractionException =
    imageFailure(
        code = ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
        category = ErrorCategory.invalidRequest,
        message = "Image URI must be http(s) without userinfo.",
    )

/**
 * Returns the failure for an image body past its ceiling.
 */
private fun imageTooLarge(): ModelInteractionException =
    imageFailure(
        code = ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE,
        category = ErrorCategory.invalidRequest,
        message = "Image URI exceeds the byte limit.",
    )

/**
 * Returns the failure for an image request that did not produce a body.
 */
private fun imageUnreadable(): ModelInteractionException =
    imageFailure(
        code = ModelInteractionErrorCodes.ARTIFACT_SOURCE_UNREADABLE,
        category = ErrorCategory.network,
        message = "Image URI request failed.",
    )

/**
 * Builds one image-read failure.
 *
 * The phase is transport. No URL or response byte is attached.
 */
private fun imageFailure(
    code: String,
    category: ErrorCategory,
    message: String,
): ModelInteractionException =
    ModelInteractionException(
        ModelInteractionError(
            code = code,
            category = category,
            phase = InteractionPhase.transport,
            message = message,
        ),
    )

/** Most redirect hops one image read will follow. */
private const val MAX_IMAGE_REDIRECTS: Int = 20

/** First success status. */
private const val HTTP_SUCCESS_START: Int = 200

/** Last success status. */
private const val HTTP_SUCCESS_END: Int = 299

/** First redirect status. */
private const val HTTP_REDIRECT_START: Int = 300

/** Last redirect status. */
private const val HTTP_REDIRECT_END: Int = 399

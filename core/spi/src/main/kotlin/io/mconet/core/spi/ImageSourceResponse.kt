// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes

/**
 * Bytes read from one image source.
 *
 * [bytes] is the image body. [contentType] is the raw Content-Type text when
 * the source reported one, including its parameters, and it is absent when
 * null. [finalUri] is the URL after redirects. This value does not recognize
 * an image signature or change the media type.
 */
data class ImageSourceResponse(
    /** Image bytes that were read. */
    val bytes: ImmutableBytes,
    /** Raw Content-Type, when the source reported one. */
    val contentType: String?,
    /** URL after redirects. */
    val finalUri: String,
)

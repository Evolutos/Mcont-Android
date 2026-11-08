// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One image whose bytes are already inline or whose source is a URI.
 *
 * [Inline] and [Uri] are different sources. An inline image carries bytes and
 * the media type supplied with those bytes. A URI image carries the original
 * URI text and does not read or decode it. [id] is the identity a message uses
 * when it refers to this image.
 */
sealed interface ImageArtifact {
    /**
     * Identity used by a message that refers to this image.
     */
    val id: OpenIdentifier

    /**
     * Image whose bytes are already available.
     *
     * [bytes] is the stored snapshot. [mediaType] is the type supplied with
     * those bytes and is not rewritten. This source has no URI.
     */
    data class Inline(
        /** Identity used by a message that refers to this image. */
        override val id: OpenIdentifier,
        /** Stored image bytes. */
        val bytes: ImmutableBytes,
        /** Media type supplied with [bytes], preserved exactly. */
        val mediaType: String,
    ) : ImageArtifact

    /**
     * Image identified by a URI.
     *
     * [uri] keeps the caller's reference, including an `http`, `https`, or
     * `data` URI. Construction does not fetch the URI or decode its payload.
     * This source has no bytes.
     */
    data class Uri(
        /** Identity used by a message that refers to this image. */
        override val id: OpenIdentifier,
        /** Original URI reference for the image source. */
        val uri: UriValue,
    ) : ImageArtifact
}

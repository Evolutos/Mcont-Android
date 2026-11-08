// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ImmutableBytes

/**
 * One image attached to a convenience conversation turn.
 *
 * Exactly one of [bytes] and [uri] is present. Inline bytes keep [mediaType].
 * A URI may omit [mediaType]. The text of either source is stored unchanged,
 * and the bytes are the supplied snapshot. This value does not read a URI,
 * detect an image signature, or build a task artifact.
 */
class ConversationImage private constructor(
    val mediaType: String?,
    val bytes: ImmutableBytes?,
    val uri: String?,
) {
    /**
     * Compares the media type and the one stored source.
     */
    override fun equals(other: Any?): Boolean {
        // The absent source is null on both sides. Bytes compare by their snapshot.
        if (other !is ConversationImage) {
            return false
        }
        return mediaType == other.mediaType && bytes == other.bytes && uri == other.uri
    }

    /**
     * Hashes the media type and the one stored source.
     */
    override fun hashCode(): Int {
        // The hash follows the same three fields as equality.
        return java.util.Objects.hash(mediaType, bytes, uri)
    }

    /**
     * Returns the media type and whichever source is present.
     */
    override fun toString(): String {
        // The text names the source. It does not decode a data URI.
        return "ConversationImage(mediaType=$mediaType, bytes=$bytes, uri=$uri)"
    }

    /**
     * Builds one image from exactly one source.
     */
    companion object {
        /**
         * Returns an image whose source is [bytes] or [uri], and not both.
         *
         * Inline bytes require a non-empty [mediaType]. A URI may omit it.
         * Neither string is trimmed. Empty bytes are still a byte source.
         *
         * @throws IllegalArgumentException when both sources are set, neither
         * source is set, or bytes have no media type.
         */
        operator fun invoke(
            mediaType: String? = null,
            bytes: ImmutableBytes? = null,
            uri: String? = null,
        ): ConversationImage {
            // One source identifies the image. The other stays absent.
            val inline = bytes != null
            val remote = uri != null
            require(inline != remote) {
                "An image needs bytes or a uri, and not both."
            }
            if (inline && mediaType.isNullOrEmpty()) {
                throw IllegalArgumentException("Inline image bytes need a media type.")
            }
            return ConversationImage(mediaType, bytes, uri)
        }
    }
}

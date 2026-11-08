// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Returns the image media type recognized from the leading bytes of [bytes].
 *
 * The recognized types are `image/png`, `image/jpeg`, `image/gif`, and
 * `image/webp`. Any other content, including a short or unrelated header,
 * returns null. The function reads the header only and does not decode the image.
 */
fun imageMediaTypeFromSignature(bytes: ImmutableBytes): String? {
    // The byte value exposes its contents as a copy. Recognition uses that copy
    // and does not retain it.
    val header = bytes.toByteArray()
    if (startsWith(header, PNG_SIGNATURE)) {
        return "image/png"
    }
    if (startsWith(header, JPEG_SIGNATURE)) {
        return "image/jpeg"
    }
    if (startsWith(header, GIF_SIGNATURE)) {
        return "image/gif"
    }
    // WebP is a RIFF container whose form type is WEBP at a fixed header offset.
    if (startsWith(header, RIFF_SIGNATURE) && startsWith(header, WEBP_SIGNATURE, WEBP_FORM_OFFSET)) {
        return "image/webp"
    }
    return null
}

/**
 * Returns whether [bytes] has [signature] at [offset].
 */
private fun startsWith(
    bytes: ByteArray,
    signature: ByteArray,
    offset: Int = 0,
): Boolean {
    // A header shorter than the signature cannot match that image type.
    if (offset < 0 || bytes.size < offset + signature.size) {
        return false
    }
    for (index in signature.indices) {
        if (bytes[offset + index] != signature[index]) {
            return false
        }
    }
    return true
}

/** PNG signature. */
private val PNG_SIGNATURE: ByteArray = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

/** JPEG start-of-image marker. */
private val JPEG_SIGNATURE: ByteArray = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

/** GIF signature prefix shared by GIF87a and GIF89a. */
private val GIF_SIGNATURE: ByteArray = byteArrayOf(0x47, 0x49, 0x46)

/** RIFF container prefix. */
private val RIFF_SIGNATURE: ByteArray = byteArrayOf(0x52, 0x49, 0x46, 0x46)

/** WebP form type. */
private val WEBP_SIGNATURE: ByteArray = byteArrayOf(0x57, 0x45, 0x42, 0x50)

/** Offset of the WebP form type inside a RIFF header. */
private const val WEBP_FORM_OFFSET: Int = 8

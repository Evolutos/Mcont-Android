// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Reads one remote image without using a model credential.
 *
 * [read] receives the source URI and the byte ceiling. The returned content
 * type is whatever the source reported. This interface does not recognize an
 * image signature, and it does not receive model headers or an authorization
 * description.
 */
fun interface ImageSourceReader {
    /**
     * Returns the bytes, raw content type, and final URL for [uri].
     *
     * [maxBytes] is the ceiling for this read.
     */
    suspend fun read(
        uri: String,
        maxBytes: Long,
    ): ImageSourceResponse
}

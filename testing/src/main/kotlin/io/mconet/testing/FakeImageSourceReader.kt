// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.spi.ImageSourceReader
import io.mconet.core.spi.ImageSourceResponse

/**
 * Script that reads one image from a URI and a byte ceiling.
 */
private typealias ImageRead = suspend (String, Long) -> ImageSourceResponse

/**
 * Image reader that returns a scripted source and keeps no caller headers.
 *
 * [read] receives only the source URI and the byte ceiling. The call record
 * stores those two facts. This reader does not accept a header list, a
 * credential, or an authorization description, and it does not recognize an
 * image signature.
 */
class FakeImageSourceReader(
    private val onRead: ImageRead,
) : ImageSourceReader {
    private val records = mutableListOf<Pair<String, Long>>()

    /**
     * Returns the reads in order.
     *
     * Each entry is the URI and the ceiling. The list is a copy of the record.
     */
    fun reads(): List<Pair<String, Long>> {
        // A caller can inspect the copy without adding a header to the record.
        return records.toList()
    }

    /**
     * Returns the scripted source for [uri] and records the ceiling.
     */
    override suspend fun read(
        uri: String,
        maxBytes: Long,
    ): ImageSourceResponse {
        // The record has no header slot. The script decides the bytes and the raw content type.
        records += uri to maxBytes
        return onRead(uri, maxBytes)
    }
}

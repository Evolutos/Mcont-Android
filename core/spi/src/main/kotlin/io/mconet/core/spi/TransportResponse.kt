// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes

/**
 * One complete transport response.
 *
 * [metadata] holds the outcome, numeric status, and headers. [body] holds the
 * response bytes. The two stay separate: reading the body does not change the
 * metadata, and the metadata does not contain the bytes.
 */
data class TransportResponse(
    /** Outcome, numeric status, and headers. */
    val metadata: TransportResponseMetadata,
    /** Complete response body. */
    val body: ImmutableBytes,
)

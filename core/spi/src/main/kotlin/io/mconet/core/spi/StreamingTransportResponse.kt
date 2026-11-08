// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import kotlinx.coroutines.flow.Flow

/**
 * Response whose body arrives as frames.
 *
 * [metadata] is available before the body is consumed. [body] is the sequence
 * of frames. This value does not buffer the frames into one byte array.
 */
class StreamingTransportResponse(
    /** Outcome, numeric status, and headers. */
    val metadata: TransportResponseMetadata,
    /** Frames of the response body. */
    val body: Flow<ImmutableBytes>,
)

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import kotlinx.coroutines.flow.Flow

/**
 * Reads response frames into one erased payload.
 *
 * [read] receives frames, the body ceiling, the frame ceiling, and a callback
 * for each text piece. It returns the aggregated payload. The interface does
 * not name a client, an engine, or a provider document.
 */
interface ServerStreamReader : RuntimeComponent {
    /**
     * Returns the payload read from [frames].
     *
     * [onText] is called with each text piece the reader recognizes. [maxBodyBytes]
     * and [maxFrameBytes] are the ceilings for this read.
     */
    suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue
}

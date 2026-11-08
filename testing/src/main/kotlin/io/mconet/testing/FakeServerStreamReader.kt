// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ServerStreamReader
import kotlinx.coroutines.flow.Flow

/**
 * Server-stream reader that returns a caller-chosen type.
 *
 * [read] accepts the frames and both ceilings, then returns an erased payload
 * whose type id is the one given to this reader. It does not decode a provider
 * document or change that type id.
 */
class FakeServerStreamReader(
    private val typeId: OpenIdentifier,
    private val value: Any? = null,
) : ServerStreamReader {
    /**
     * Identity of this test reader.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "server-stream.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns [typeId] and the stored value.
     *
     * [frames], [maxBodyBytes], and [maxFrameBytes] are the read input.
     * [onText] is not called. The type id is not rewritten.
     */
    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue {
        // The payload uses the caller's type id. The frames are not interpreted.
        return ErasedRuntimeValue(typeId, value)
    }
}

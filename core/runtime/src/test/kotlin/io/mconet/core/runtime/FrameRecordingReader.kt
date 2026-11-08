// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ServerStreamReader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList

/**
 * Reader that records frames and ceilings and returns [typeId].
 *
 * The type id is not chosen from the frames.
 */
internal class FrameRecordingReader(
    private val typeId: OpenIdentifier,
) : ServerStreamReader {
    /** Frames received by [read], in order. */
    var frames: List<ImmutableBytes> = emptyList()

    /** Body ceiling supplied to [read]. */
    var maxBodyBytes: Long = -1

    /** Frame ceiling supplied to [read]. */
    var maxFrameBytes: Long = -1

    /**
     * Identity of this recording reader.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "server-stream.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records [frames] and both ceilings, then returns [typeId].
     */
    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue {
        // The ceilings are the call limits. The type id is not replaced from the frames.
        this.frames = frames.toList()
        this.maxBodyBytes = maxBodyBytes
        this.maxFrameBytes = maxFrameBytes
        return ErasedRuntimeValue(typeId, "read")
    }
}

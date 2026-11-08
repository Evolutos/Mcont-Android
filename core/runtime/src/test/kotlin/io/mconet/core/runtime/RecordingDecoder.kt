// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadDecoder

/**
 * Decoder that records each body and returns [typeId].
 *
 * [responseTypeId] is the descriptor port. The bytes are not interpreted.
 */
internal class RecordingDecoder(
    private val typeId: OpenIdentifier,
    responseTypeId: OpenIdentifier,
) : PayloadDecoder {
    /** Bodies received by [decode], in call order. */
    val bodies: MutableList<ImmutableBytes> = mutableListOf()

    /**
     * Identity of this recording decoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "decoder.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
            responseTypeId = responseTypeId,
        )

    /**
     * Records [bytes] and returns [typeId].
     */
    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The body is kept so a test can see which response reached this decoder.
        bodies += bytes
        return ErasedRuntimeValue(typeId, bytes)
    }
}

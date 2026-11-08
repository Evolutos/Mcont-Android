// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadDecoder

/**
 * Decoder that returns a caller-chosen type id.
 *
 * [decode] ignores the shape of the bytes and returns [typeId] with the
 * configured value. [responseTypeId] is the descriptor port and may differ
 * from [typeId]. [capabilities] are the descriptor snapshot. It does not
 * choose a type id from the bytes or read response metadata.
 */
class FakePayloadDecoder(
    private val typeId: OpenIdentifier,
    private val value: Any? = null,
    responseTypeId: OpenIdentifier? = null,
    capabilities: Set<OpenIdentifier> = emptySet(),
) : PayloadDecoder {
    /**
     * Identity of this test decoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "decoder.fake",
            version = "0.1.0",
            capabilities = capabilities,
            source = ComponentDescriptor.APPLICATION,
            responseTypeId = responseTypeId,
        )

    /**
     * Returns [typeId] and the configured value.
     *
     * [bytes] do not select another type id.
     */
    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The configured id is the result. The bytes stay opaque.
        return ErasedRuntimeValue(typeId, value)
    }
}

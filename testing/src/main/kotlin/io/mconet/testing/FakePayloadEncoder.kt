// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadEncoder

/**
 * Encoder that returns scripted bytes and keeps the payload type id.
 *
 * [encode] records [ErasedRuntimeValue.typeId] as supplied and returns the
 * configured bytes. It does not replace the type id, interpret the payload as
 * JSON, or send the bytes.
 */
class FakePayloadEncoder(
    private val bytes: ImmutableBytes = ImmutableBytes.EMPTY,
) : PayloadEncoder {
    private val recordedTypeIds = mutableListOf<OpenIdentifier>()

    /**
     * Identity of this test encoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "encoder.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the type ids seen by [encode], in order.
     *
     * The list is a copy of the record.
     */
    fun typeIds(): List<OpenIdentifier> {
        // The copy preserves the ids that were encoded. It does not assign new ones.
        return recordedTypeIds.toList()
    }

    /**
     * Records [value]'s type id and returns the scripted bytes.
     */
    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // The id is stored unchanged. The bytes are not a rewrite of that id.
        recordedTypeIds += value.typeId
        return bytes
    }
}

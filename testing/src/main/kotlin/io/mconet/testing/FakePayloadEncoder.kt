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
 * configured bytes. [requestTypeId] is the descriptor port and may differ from
 * the ids recorded at encode time. [capabilities] are the descriptor snapshot.
 * It does not replace a type id, interpret the payload as JSON, or send the bytes.
 */
class FakePayloadEncoder(
    private val bytes: ImmutableBytes = ImmutableBytes.EMPTY,
    requestTypeId: OpenIdentifier? = null,
    capabilities: Set<OpenIdentifier> = emptySet(),
) : PayloadEncoder {
    private val recordedTypeIds = mutableListOf<OpenIdentifier>()

    /**
     * Identity of this test encoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "encoder.fake",
            version = "0.1.0",
            capabilities = capabilities,
            source = ComponentDescriptor.APPLICATION,
            requestTypeId = requestTypeId,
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

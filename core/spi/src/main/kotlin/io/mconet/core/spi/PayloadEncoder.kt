// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes

/**
 * Encodes one erased payload into bytes.
 *
 * [encode] receives the payload after its type has been selected. The interface
 * does not require the payload or the bytes to be JSON, and it does not send
 * the bytes or authorize a request.
 */
interface PayloadEncoder : RuntimeComponent {
    /**
     * Returns the encoded bytes for [value].
     *
     * The bytes are the transport body. [value]'s type id is not required to
     * appear inside them.
     */
    suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes
}

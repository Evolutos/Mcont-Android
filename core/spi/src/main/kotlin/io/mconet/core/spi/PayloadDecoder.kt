// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes

/**
 * Decodes bounded response bytes into an erased payload.
 *
 * [decode] receives only the bytes. It does not receive response metadata,
 * choose another component, or recognize a provider request or response type.
 */
interface PayloadDecoder : RuntimeComponent {
    /**
     * Returns the erased payload read from [bytes].
     *
     * The returned type id is chosen by the decoder. The bytes are not assumed
     * to be a particular provider document.
     */
    suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue
}

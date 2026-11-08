// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Checks that a decoder returns an erased value and does not name a provider document.
 */
class PayloadDecoderTest {
    /**
     * Returns the byte length under a generic type id.
     */
    @Test
    fun returnsAnErasedValueForTheBytes() {
        val decoder = LengthDecoder()
        val decoded = runBlocking { decoder.decode(ImmutableBytes.copyOf(byteArrayOf(1, 2, 3))) }

        // The payload is the length. It is not a provider response object.
        assertEquals("json.value", decoded.typeId.value)
        assertEquals(3, assertIs<Int>(decoded.value))
    }
}

/**
 * Decoder that reports how many bytes it received.
 */
private class LengthDecoder : PayloadDecoder {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "bytes.decoder",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The size is the payload. The bytes are not read as a provider document.
        return ErasedRuntimeValue(OpenIdentifier.of("json.value"), bytes.size)
    }
}

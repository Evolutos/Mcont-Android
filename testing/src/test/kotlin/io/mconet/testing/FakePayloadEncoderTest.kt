// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ErasedRuntimeValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that encoding records the payload type id unchanged.
 */
class FakePayloadEncoderTest {
    /**
     * Keeps the supplied type id and returns the scripted bytes.
     */
    @Test
    fun keepsThePayloadTypeId() {
        val typeId = OpenIdentifier.of("json.value")
        val value = ErasedRuntimeValue(typeId, " { ")
        val bytes = ImmutableBytes.copyOf(byteArrayOf(4, 5))
        val encoder = FakePayloadEncoder(bytes)
        val encoded = runBlocking { encoder.encode(value) }

        // The recorded id is the same text. The payload text is not turned into another id.
        assertEquals(typeId, encoder.typeIds().single())
        assertEquals("json.value", value.typeId.value)
        assertEquals(listOf<Byte>(4, 5), encoded.toByteArray().toList())
    }
}

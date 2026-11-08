// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that an encoder returns bytes without requiring JSON.
 */
class PayloadEncoderTest {
    /**
     * Encodes a non-JSON payload as the bytes the encoder chooses.
     */
    @Test
    fun encodesWithoutRequiringJson() {
        val encoder = FixedEncoder(byteArrayOf(9, 8))
        val value = ErasedRuntimeValue(OpenIdentifier.of("bytes.raw"), "not json")
        val encoded = runBlocking { encoder.encode(value) }

        // The result is the encoder's bytes. The text is not parsed as JSON.
        assertEquals(listOf<Byte>(9, 8), encoded.toByteArray().toList())
    }
}

/**
 * Encoder that returns one fixed byte snapshot.
 */
private class FixedEncoder(
    bytes: ByteArray,
) : PayloadEncoder {
    private val encoded: ImmutableBytes = ImmutableBytes.copyOf(bytes)

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "bytes.encoder",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // The stored bytes are the body. The payload is not inspected as JSON.
        return encoded
    }
}

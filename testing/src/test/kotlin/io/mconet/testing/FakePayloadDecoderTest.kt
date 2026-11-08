// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that decoding returns the configured type id.
 */
class FakePayloadDecoderTest {
    /**
     * Returns the configured type id for bytes that do not name it.
     */
    @Test
    fun returnsTheConfiguredTypeId() {
        val typeId = OpenIdentifier.of("json.value")
        val decoder = FakePayloadDecoder(typeId, value = "payload")
        val decoded = runBlocking { decoder.decode(ImmutableBytes.copyOf(byteArrayOf(9))) }

        // The bytes did not replace the configured id or the stored value.
        assertEquals(typeId, decoded.typeId)
        assertEquals("json.value", decoded.typeId.value)
        assertEquals("payload", decoded.value)
    }
}

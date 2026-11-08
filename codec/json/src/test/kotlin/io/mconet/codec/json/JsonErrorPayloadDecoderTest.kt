// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Checks that an error body is a JSON value and keeps its own decoder identity.
 */
class JsonErrorPayloadDecoderTest {
    /**
     * Returns `json.value` and does not use the success decoder's name.
     */
    @Test
    fun returnsTheJsonValueType() {
        val decoder = JsonErrorPayloadDecoder()
        val decoded = runBlocking { decoder.decode(ImmutableBytes.copyOf("{\"error\":\"bad\"}".encodeToByteArray())) }
        val obj = assertIs<JsonValue.ObjectValue>(decoded.value)

        // The payload type is the JSON port. The component name stays the error decoder.
        assertEquals("json.value", decoded.typeId.value)
        assertEquals("bad", assertIs<JsonValue.StringValue>(obj["error"]).value)
        assertEquals("json-error-payload-decoder", decoder.descriptor.name)
        assertEquals("json.value", decoder.descriptor.responseTypeId?.value)
    }
}

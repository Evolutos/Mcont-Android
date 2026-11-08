// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that an erased value keeps its type identity separate from the payload.
 */
class ErasedRuntimeValueTest {
    /**
     * Stores a null payload without inventing a schema.
     */
    @Test
    fun storesANullPayloadWithoutASchema() {
        val erased =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of("json.value"),
                value = null,
            )

        // The type id is not derived from the payload, and a null payload is not a missing value.
        assertEquals("json.value", erased.typeId.value)
        assertNull(erased.value)
        assertNull(erased.schemaId)
    }

    /**
     * Keeps the schema text and does not interpret the payload.
     */
    @Test
    fun keepsTheSchemaAndThePayloadSeparate() {
        val payload = JsonValue.StringValue("{ not parsed }")
        val erased =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of("protocol.openai.chat-response"),
                value = payload,
                schemaId = " schema.chat ",
            )

        // Changing the type id does not change the payload object or the schema text.
        assertEquals(payload, erased.value)
        assertEquals(" schema.chat ", erased.schemaId)
        assertEquals(
            erased.value,
            erased.copy(typeId = OpenIdentifier.of("json.value")).value,
        )
    }
}

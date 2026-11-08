// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that a convenience tool keeps its declaration and no implementation.
 */
class ConversationToolTest {
    /**
     * Stores the name and schema, and leaves the description absent.
     */
    @Test
    fun storesANameAndSchemaWithoutADescription() {
        val schema = JsonValue.ObjectValue.of(listOf("type" to JsonValue.StringValue("object")))
        val tool = ConversationTool(OpenIdentifier.of("tool.lookup"), schema)

        // The schema object is the same snapshot. No description is invented.
        assertEquals("tool.lookup", tool.name.value)
        assertEquals(schema, tool.parameters)
        assertNull(tool.description)
    }

    /**
     * Keeps an empty description instead of treating it as absent.
     */
    @Test
    fun keepsAnEmptyDescription() {
        val schema = JsonValue.ObjectValue.of(emptyList())
        val tool =
            ConversationTool(
                name = OpenIdentifier.of("tool.lookup"),
                parameters = schema,
                description = "  ",
            )

        // Spaces are guidance text. They are not trimmed away.
        assertEquals("  ", tool.description)
        assertEquals(tool, ConversationTool(OpenIdentifier.of("tool.lookup"), schema, "  "))
    }
}

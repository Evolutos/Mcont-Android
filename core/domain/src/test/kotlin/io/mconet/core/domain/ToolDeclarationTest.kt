// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that a tool declaration stores its name, description, and schema.
 */
class ToolDeclarationTest {
    /**
     * Omits the description and keeps the schema object without reading it.
     */
    @Test
    fun storesTheNameAndSchemaWithoutADescription() {
        val schema =
            JsonValue.ObjectValue.of(
                listOf("type" to JsonValue.StringValue("object")),
            )
        val declaration =
            ToolDeclaration(
                name = OpenIdentifier.of("lookup.weather"),
                parameters = schema,
            )

        // No description is null. The schema member stays an uninterpreted JSON object.
        assertEquals(OpenIdentifier.of("lookup.weather"), declaration.name)
        assertNull(declaration.description)
        assertEquals(JsonValue.StringValue("object"), declaration.parameters["type"])
    }

    /**
     * Keeps a description exactly, including surrounding spaces.
     */
    @Test
    fun keepsTheDescriptionText() {
        val declaration =
            ToolDeclaration(
                name = OpenIdentifier.of("lookup.weather"),
                parameters = JsonValue.ObjectValue.of(emptyList()),
                description = "  city ",
            )

        // Spaces are part of the guidance. They are not trimmed.
        assertEquals("  city ", declaration.description)
    }
}

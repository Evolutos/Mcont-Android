// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks duplicate function-name detection.
 */
class DuplicateToolDeclarationTest {
    /**
     * Accepts an empty list and declarations whose names differ.
     */
    @Test
    fun acceptsDistinctNames() {
        val schema = JsonValue.ObjectValue.of(emptyList())
        val declarations =
            listOf(
                ToolDeclaration(OpenIdentifier.of("lookup.weather"), schema),
                ToolDeclaration(OpenIdentifier.of("Lookup.weather"), schema, "other case"),
            )

        // Case is part of the name, so these two declarations can both be offered.
        assertNull(duplicateToolDeclaration(emptyList()))
        assertNull(duplicateToolDeclaration(declarations))
    }

    /**
     * Returns the stable duplicate code when a name is repeated.
     */
    @Test
    fun returnsTheDuplicateCodeForARepeatedName() {
        val schema = JsonValue.ObjectValue.of(emptyList())
        val declarations =
            listOf(
                ToolDeclaration(OpenIdentifier.of("lookup.weather"), schema),
                ToolDeclaration(OpenIdentifier.of("lookup.time"), schema),
                ToolDeclaration(OpenIdentifier.of("lookup.weather"), schema, "again"),
            )

        val error = duplicateToolDeclaration(declarations)

        // The repeated name fails even when the description differs. The code is the stable failure.
        assertEquals(ModelInteractionErrorCodes.DUPLICATE_TOOL_DECLARATION, error?.code)
        assertEquals(ErrorCategory.invalidRequest, error?.category)
        assertEquals(InteractionPhase.validation, error?.phase)
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Checks that a tool call keeps its raw argument text.
 */
class ToolCallTest {
    /**
     * Stores the id, name, and argument text without parsing the text.
     */
    @Test
    fun keepsTheArgumentTextExactly() {
        val call =
            ToolCall(
                id = OpenIdentifier.of("call.1"),
                name = OpenIdentifier.of("lookup.weather"),
                arguments = " { not json } ",
            )

        // The spaces and the incomplete object stay. They are not turned into a JSON value.
        assertEquals(OpenIdentifier.of("call.1"), call.id)
        assertEquals(OpenIdentifier.of("lookup.weather"), call.name)
        assertEquals(" { not json } ", call.arguments)
        assertNotEquals(call, call.copy(arguments = "{ not json }"))
    }
}

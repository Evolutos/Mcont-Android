// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

/**
 * Checks query name case, original values, and line-break rejection.
 */
class QueryFieldTest {
    /**
     * Keeps the name case and the value text, including spaces.
     */
    @Test
    fun keepsNameCaseAndTheOriginalValue() {
        val field = QueryField.of("Region", " us east ")

        // Nothing is lowercased, trimmed, or percent-encoded.
        assertEquals("Region", field.name)
        assertEquals(" us east ", field.value)
        assertNotEquals(field, QueryField.of("region", " us east "))
    }

    /**
     * Keeps repeated names as separate occurrences in the given order.
     */
    @Test
    fun preservesRepeatedNamesInOrder() {
        val fields =
            listOf(
                QueryField.of("q", "one"),
                QueryField.of("page", "2"),
                QueryField.of("q", "two"),
            )

        // The second q is not merged into the first.
        assertEquals(listOf("q", "page", "q"), fields.map { field -> field.name })
        assertEquals(listOf("one", "2", "two"), fields.map { field -> field.value })
    }

    /**
     * Rejects CR or LF in the name or the value.
     */
    @Test
    fun rejectsLineBreaks() {
        assertFailsWith<IllegalArgumentException> {
            QueryField.of("q\n", "one")
        }
        assertFailsWith<IllegalArgumentException> {
            QueryField.of("q", "one\r")
        }
    }
}

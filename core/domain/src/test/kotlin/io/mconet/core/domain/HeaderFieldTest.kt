// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Checks header name comparison, original values, and line-break rejection.
 */
class HeaderFieldTest {
    /**
     * Stores a lowercase name and the value without trimming it.
     */
    @Test
    fun comparesNamesInLowercaseAndKeepsTheValue() {
        val mixed = HeaderField.of("Content-Type", " text/plain ")
        val lower = HeaderField.of("content-type", " text/plain ")

        // Capitalization of the name does not create a different field.
        assertEquals("content-type", mixed.name)
        assertEquals(" text/plain ", mixed.value)
        assertEquals(lower, mixed)
    }

    /**
     * Keeps repeated names as separate occurrences in the given order.
     */
    @Test
    fun preservesRepeatedNamesInOrder() {
        val fields =
            listOf(
                HeaderField.of("Accept", "text/plain"),
                HeaderField.of("X-Trace", "one"),
                HeaderField.of("accept", "application/json"),
            )

        // The second Accept is not merged into the first, and the middle field stays between them.
        assertEquals(
            listOf("accept", "x-trace", "accept"),
            fields.map { field -> field.name },
        )
        assertEquals(listOf("text/plain", "one", "application/json"), fields.map { field -> field.value })
    }

    /**
     * Rejects CR or LF in the name or the value.
     */
    @Test
    fun rejectsLineBreaks() {
        assertFailsWith<IllegalArgumentException> {
            HeaderField.of("Accept\r", "text/plain")
        }
        assertFailsWith<IllegalArgumentException> {
            HeaderField.of("Accept", "text/plain\n")
        }
        assertFailsWith<IllegalArgumentException> {
            HeaderField.of("Not A Token", "text/plain")
        }
    }
}

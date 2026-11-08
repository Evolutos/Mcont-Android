// Copyright © 2026 Mcont.

package io.mconet.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Checks that a text fragment keeps the supplied characters.
 */
class TextStreamEventTest {
    /**
     * Stores empty text and surrounding spaces without rewriting them.
     */
    @Test
    fun storesTheSuppliedText() {
        val empty = TextStreamEvent("")
        val spaced = TextStreamEvent("  hi  ")

        // Equality follows the text. A different string is a different fragment.
        assertEquals("", empty.text)
        assertEquals("  hi  ", spaced.text)
        assertEquals(TextStreamEvent("  hi  "), spaced)
        assertNotEquals(empty, spaced)
    }
}

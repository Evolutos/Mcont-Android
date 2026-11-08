// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for standard and unknown interaction modes.
 */
class InteractionModeTest {
    /**
     * Exposes the standard modes with their wire spelling.
     */
    @Test
    fun storesTheStandardModes() {
        // The constant names are Kotlin names. The stored text keeps the wire spelling.
        assertEquals("unary", InteractionMode.unary.value)
        assertEquals("server_stream", InteractionMode.serverStream.value)
        assertEquals(InteractionMode.unary, InteractionMode.parse("unary"))
        assertEquals(InteractionMode.serverStream, InteractionMode.parse("server_stream"))
    }

    /**
     * Stores a mode that is not one of the standard modes.
     */
    @Test
    fun storesAnUnknownMode() {
        val mode = InteractionMode.parse("client_stream")

        // The extension stays client_stream. It is not changed into a standard mode.
        assertEquals("client_stream", mode?.value)
        assertNotEquals(InteractionMode.unary, mode)
        assertNotEquals(InteractionMode.serverStream, mode)
    }

    /**
     * Rejects identifier grammar failures and preserves case.
     */
    @Test
    fun rejectsIllegalModeTextAndKeepsCase() {
        // A space is illegal and is not trimmed into the unary mode.
        assertNull(InteractionMode.parse(" unary"))
        assertFailsWith<IllegalArgumentException> {
            InteractionMode.of(" ")
        }
        assertNotEquals(InteractionMode.unary, InteractionMode.of("Unary"))
    }
}

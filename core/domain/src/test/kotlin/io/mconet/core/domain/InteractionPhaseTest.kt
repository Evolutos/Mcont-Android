// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for the standard [InteractionPhase] names and unknown names.
 */
class InteractionPhaseTest {
    /**
     * Exposes the eight runtime stages with their wire spelling.
     */
    @Test
    fun storesTheEightStandardPhases() {
        val phases =
            listOf(
                InteractionPhase.validation to "validation",
                InteractionPhase.resolution to "resolution",
                InteractionPhase.planning to "planning",
                InteractionPhase.encoding to "encoding",
                InteractionPhase.authorization to "authorization",
                InteractionPhase.transport to "transport",
                InteractionPhase.decoding to "decoding",
                InteractionPhase.responseParsing to "response_parsing",
            )

        // Each constant round-trips through parse and keeps its underscore spelling.
        phases.forEach { (phase, wire) ->
            assertEquals(wire, phase.value)
            assertEquals(phase, InteractionPhase.parse(wire))
        }
    }

    /**
     * Stores an identifier that is not one of the eight standard stages.
     */
    @Test
    fun storesAnUnknownPhase() {
        val phase = InteractionPhase.parse("vendor.custom-phase")

        // The extension name is kept verbatim and is distinct from validation.
        assertEquals("vendor.custom-phase", phase?.value)
        assertNotEquals(InteractionPhase.validation, phase)
        assertEquals(phase, InteractionPhase.of("vendor.custom-phase"))
    }

    /**
     * Rejects text that is not an open identifier, including a different case.
     */
    @Test
    fun rejectsIllegalPhaseTextAndKeepsCase() {
        // Whitespace cannot become the validation stage by trimming.
        assertNull(InteractionPhase.parse(" validation"))
        assertFailsWith<IllegalArgumentException> {
            InteractionPhase.of(" ")
        }

        // Different case is a legal unknown phase, not the standard constant.
        val upper = InteractionPhase.of("Validation")
        assertEquals("Validation", upper.value)
        assertNotEquals(InteractionPhase.validation, upper)
    }
}

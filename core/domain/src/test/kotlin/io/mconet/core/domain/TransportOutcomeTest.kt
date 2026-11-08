// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for the three standard [TransportOutcome] values.
 */
class TransportOutcomeTest {
    /**
     * Exposes success, service error, and transport error with their wire spelling.
     */
    @Test
    fun storesTheThreeStandardOutcomes() {
        val outcomes =
            listOf(
                TransportOutcome.success to "success",
                TransportOutcome.serviceError to "service_error",
                TransportOutcome.transportError to "transport_error",
            )

        // Each constant keeps its spelling and parses back to itself.
        outcomes.forEach { (outcome, wire) ->
            assertEquals(wire, outcome.value)
            assertEquals(outcome, TransportOutcome.parse(wire))
        }
    }

    /**
     * Stores an outcome outside the three standard values.
     */
    @Test
    fun storesAnUnknownOutcome() {
        val outcome = TransportOutcome.parse("vendor.custom-outcome")

        // The extension is not rewritten into transport_error.
        assertEquals("vendor.custom-outcome", outcome?.value)
        assertNotEquals(TransportOutcome.transportError, outcome)
    }

    /**
     * Rejects identifier grammar failures and preserves case.
     */
    @Test
    fun rejectsIllegalOutcomeTextAndKeepsCase() {
        // Whitespace cannot become the success outcome.
        assertNull(TransportOutcome.parse(" success"))
        assertFailsWith<IllegalArgumentException> {
            TransportOutcome.of(" ")
        }
        assertNotEquals(TransportOutcome.success, TransportOutcome.of("Success"))
    }
}

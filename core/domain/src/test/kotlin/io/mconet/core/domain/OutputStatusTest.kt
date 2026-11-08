// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for standard and unknown [OutputStatus] values.
 */
class OutputStatusTest {
    /**
     * Exposes every standard status with its wire spelling.
     */
    @Test
    fun storesTheStandardStatuses() {
        val statuses =
            listOf(
                OutputStatus.completed to "completed",
                OutputStatus.requiresAction to "requires_action",
                OutputStatus.incomplete to "incomplete",
                OutputStatus.refused to "refused",
                OutputStatus.filtered to "filtered",
                OutputStatus.cancelled to "cancelled",
                OutputStatus.failed to "failed",
                OutputStatus.unknown to "unknown",
            )

        // Each constant keeps its spelling and parses back to itself.
        statuses.forEach { (status, wire) ->
            assertEquals(wire, status.value)
            assertEquals(status, OutputStatus.parse(wire))
        }
    }

    /**
     * Stores a status that is not in the standard vocabulary.
     */
    @Test
    fun storesAnUnknownStatus() {
        val status = OutputStatus.parse("vendor.custom-status")

        // The extension is not collapsed to the unknown constant.
        assertEquals("vendor.custom-status", status?.value)
        assertNotEquals(OutputStatus.unknown, status)
    }

    /**
     * Rejects identifier grammar failures and preserves case.
     */
    @Test
    fun rejectsIllegalStatusTextAndKeepsCase() {
        // A space is illegal and is not trimmed into a standard status.
        assertNull(OutputStatus.parse(" completed"))
        assertFailsWith<IllegalArgumentException> {
            OutputStatus.of(" ")
        }
        assertNotEquals(OutputStatus.completed, OutputStatus.of("Completed"))
    }
}

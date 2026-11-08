// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks finish-reason status mapping.
 */
class OutputStatusForFinishReasonTest {
    /**
     * Maps the standard reasons and leaves any other legal reason unknown.
     */
    @Test
    fun mapsStandardReasonsAndKeepsTheReasonText() {
        val custom = OpenIdentifier.of("vendor.custom")

        // The status changes. The identifier text does not.
        assertEquals(OutputStatus.completed, outputStatusForFinishReason(OpenIdentifier.of("stop")))
        assertEquals(OutputStatus.incomplete, outputStatusForFinishReason(OpenIdentifier.of("length")))
        assertEquals(OutputStatus.filtered, outputStatusForFinishReason(OpenIdentifier.of("content_filter")))
        assertEquals(OutputStatus.requiresAction, outputStatusForFinishReason(OpenIdentifier.of("tool_calls")))
        assertEquals(OutputStatus.requiresAction, outputStatusForFinishReason(OpenIdentifier.of("function_call")))
        assertEquals(OutputStatus.unknown, outputStatusForFinishReason(custom))
        assertEquals("vendor.custom", custom.value)
        assertEquals(OutputStatus.unknown, outputStatusForFinishReason(OpenIdentifier.of("Stop")))
    }
}

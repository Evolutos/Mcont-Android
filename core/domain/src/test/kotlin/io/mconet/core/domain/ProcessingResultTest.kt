// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Checks success and failure outcomes of [ProcessingResult].
 */
class ProcessingResultTest {
    /**
     * Carries a produced value and an empty diagnostic snapshot by default.
     */
    @Test
    fun successCarriesTheValue() {
        val result = ProcessingResult.Success("hello")

        // The value is available and no diagnostics were recorded.
        assertEquals("hello", result.value)
        assertTrue(result.diagnostics.isEmpty())
        assertEquals(result, ProcessingResult.Success("hello"))
    }

    /**
     * Carries the failure record.
     */
    @Test
    fun failureCarriesTheError() {
        val error =
            ModelInteractionError(
                code = "missing_service_endpoint",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "Service endpoint is absent.",
            )
        val result = ProcessingResult.Failure(error)

        // The failure is the same record, and a success is a different outcome.
        val failure = assertIs<ProcessingResult.Failure>(result)
        assertEquals(error, failure.error)
        assertNotEquals<ProcessingResult<String>>(result, ProcessingResult.Success("hello"))
    }

    /**
     * Copies diagnostics at construction.
     */
    @Test
    fun snapshotsDiagnostics() {
        val diagnostic =
            Diagnostic(
                code = "notice",
                severity = Diagnostic.Severity.Info,
                phase = InteractionPhase.planning,
                message = "Noted.",
            )
        val source = mutableListOf(diagnostic)
        val result = ProcessingResult.Success(value = 1, diagnostics = source)

        // A write after construction stays on the caller's list.
        source.clear()
        assertEquals(listOf(diagnostic), result.diagnostics)
    }
}

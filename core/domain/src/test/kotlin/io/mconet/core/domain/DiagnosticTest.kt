// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks the required and optional fields of a [Diagnostic].
 */
class DiagnosticTest {
    /**
     * Stores the four required fields and leaves the optional fields absent.
     */
    @Test
    fun storesRequiredFieldsWithoutOptionalContext() {
        val diagnostic =
            Diagnostic(
                code = "missing_service_endpoint",
                severity = Diagnostic.Severity.Error,
                phase = InteractionPhase.validation,
                message = "Service endpoint is absent.",
            )

        // Omitted path, service, and details stay absent rather than becoming empty values.
        assertEquals("missing_service_endpoint", diagnostic.code)
        assertEquals(Diagnostic.Severity.Error, diagnostic.severity)
        assertEquals(InteractionPhase.validation, diagnostic.phase)
        assertEquals("Service endpoint is absent.", diagnostic.message)
        assertNull(diagnostic.path)
        assertNull(diagnostic.serviceId)
        assertNull(diagnostic.details)
    }

    /**
     * Stores a path, a service identifier, and JSON details when they are supplied.
     */
    @Test
    fun storesOptionalContext() {
        val details = JsonValue.ObjectValue.of(listOf("retryable" to JsonValue.BooleanValue(false)))
        val diagnostic =
            Diagnostic(
                code = "service_access_incomplete",
                severity = Diagnostic.Severity.Warning,
                phase = InteractionPhase.resolution,
                message = "Access is incomplete.",
                path = "serviceAccess.endpoint",
                serviceId = OpenIdentifier.of("service.chat"),
                details = details,
            )

        // Optional fields round-trip, and details remain the supplied JSON value.
        assertEquals("serviceAccess.endpoint", diagnostic.path)
        assertEquals("service.chat", diagnostic.serviceId?.value)
        assertEquals(details, diagnostic.details)
        assertEquals(diagnostic, diagnostic.copy())
    }

    /**
     * Uses the three severity spellings and no other values.
     */
    @Test
    fun storesThreeSeverities() {
        val severities =
            listOf(
                Diagnostic.Severity.Info to "info",
                Diagnostic.Severity.Warning to "warning",
                Diagnostic.Severity.Error to "error",
            )

        // The spelling is the stable text, and the enum has exactly these entries.
        severities.forEach { (severity, spelling) ->
            assertEquals(spelling, severity.value)
        }
        assertEquals(3, Diagnostic.Severity.entries.size)
    }
}

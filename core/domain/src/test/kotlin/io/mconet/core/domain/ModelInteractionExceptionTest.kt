// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks that [ModelInteractionException] exposes its failure record.
 */
class ModelInteractionExceptionTest {
    /**
     * Uses the record message and cause as the exception message and cause.
     */
    @Test
    fun usesTheRecordMessageAndCause() {
        val cause = IllegalStateException("transport closed")
        val error =
            ModelInteractionError(
                code = "transport_failed",
                category = ErrorCategory.network,
                phase = InteractionPhase.transport,
                message = "Transport failed.",
                cause = cause,
            )
        val exception = ModelInteractionException(error)

        // The catch site sees the same record, message, and throwable.
        assertSame(error, exception.error)
        assertEquals("Transport failed.", exception.message)
        assertSame(cause, exception.cause)
    }

    /**
     * Leaves the exception cause empty when the record has no cause.
     */
    @Test
    fun leavesTheCauseEmptyWhenTheRecordHasNone() {
        val error =
            ModelInteractionError(
                code = "missing_service_endpoint",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "Service endpoint is absent.",
            )
        val exception = ModelInteractionException(error)

        // No throwable is invented for a failure that was produced directly.
        assertSame(error, exception.error)
        assertNull(exception.cause)
    }
}

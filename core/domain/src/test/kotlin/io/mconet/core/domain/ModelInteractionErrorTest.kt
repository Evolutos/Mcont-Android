// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks the fields and string form of [ModelInteractionError].
 */
class ModelInteractionErrorTest {
    /**
     * Stores the classification and leaves the cause absent.
     */
    @Test
    fun storesClassificationWithoutACause() {
        val error =
            ModelInteractionError(
                code = "missing_service_endpoint",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "Service endpoint is absent.",
            )

        // The four classification fields are present and no throwable is attached.
        assertEquals("missing_service_endpoint", error.code)
        assertEquals(ErrorCategory.invalidRequest, error.category)
        assertEquals(InteractionPhase.validation, error.phase)
        assertEquals("Service endpoint is absent.", error.message)
        assertNull(error.cause)
        assertEquals(error, sameClassification())
    }

    /**
     * Keeps the cause available to callers and out of [ModelInteractionError.toString].
     */
    @Test
    fun retainsTheCauseWithoutCopyingItsMessage() {
        val cause = IllegalStateException("secret-token")
        val error = sameClassification(cause)
        val rendered = error.toString()

        // Callers can read the original throwable, but its message is not rendered.
        assertSame(cause, error.cause)
        assertFalse(rendered.contains("secret-token"))
        assertNotEquals(error, sameClassification())
        assertNotEquals(error, sameClassification(IllegalStateException("secret-token")))
    }
}

/**
 * Builds one classification, with [cause] attached when supplied.
 *
 * The helper keeps the field assertions focused on the difference under test.
 */
private fun sameClassification(cause: Throwable? = null): ModelInteractionError {
    // Every comparison uses this same code, category, phase, and message.
    return ModelInteractionError(
        code = "missing_service_endpoint",
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = "Service endpoint is absent.",
        cause = cause,
    )
}

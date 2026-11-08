// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks the three response byte ceilings.
 *
 * The expected numbers are the portable 16 MiB, 1 MiB, and 2 MiB limits.
 */
class ResponseByteLimitsTest {
    /**
     * Requires every ceiling to be the specified positive safe integer.
     */
    @Test
    fun storesPositiveSafeIntegerCeilings() {
        val ceilings =
            listOf(
                ResponseByteLimits.MAX_RESPONSE_BODY_BYTES to 16_777_216L,
                ResponseByteLimits.MAX_STREAMING_ERROR_BODY_BYTES to 1_048_576L,
                ResponseByteLimits.MAX_FRAME_BYTES to 2_097_152L,
            )

        // Each constant is the stated mebibyte size, positive, and exactly
        // representable by a JavaScript safe integer.
        ceilings.forEach { (actual, expected) ->
            assertEquals(expected, actual)
            assertTrue(actual > 0L)
            assertTrue(actual <= MAX_SAFE_INTEGER)
        }
    }
}

/**
 * Largest integer that JavaScript can represent exactly.
 *
 * A byte ceiling shared with the Web SDK must stay at or below this value.
 */
private const val MAX_SAFE_INTEGER: Long = 9_007_199_254_740_991L

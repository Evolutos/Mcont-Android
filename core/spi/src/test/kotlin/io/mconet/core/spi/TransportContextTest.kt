// Copyright © 2026 Mcont.

package io.mconet.core.spi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * Checks the deadline and response-body ceiling on a transport context.
 */
class TransportContextTest {
    /**
     * Stores a missing deadline and a positive body ceiling.
     */
    @Test
    fun storesAMissingDeadlineAndTheBodyCeiling() {
        val context = TransportContext(deadline = null, maxResponseBodyBytes = 16L)

        // No deadline is null. The ceiling is the supplied positive count.
        assertNull(context.deadline)
        assertEquals(16L, context.maxResponseBodyBytes)
    }

    /**
     * Stores an instant and accepts the largest safe integer.
     */
    @Test
    fun storesADeadlineAndTheLargestSafeCeiling() {
        val deadline = Instant.fromEpochMilliseconds(1_700_000_000_000)
        val context = TransportContext(deadline, 9007199254740991L)

        // The instant is kept, and the largest safe integer is a legal ceiling.
        assertEquals(deadline, context.deadline)
        assertEquals(9007199254740991L, context.maxResponseBodyBytes)
    }

    /**
     * Rejects zero, a negative count, and a count past the safe integer span.
     */
    @Test
    fun rejectsACeilingThatIsNotAPositiveSafeInteger() {
        assertFailsWith<IllegalArgumentException> {
            TransportContext(null, 0L)
        }
        assertFailsWith<IllegalArgumentException> {
            TransportContext(null, -1L)
        }
        assertFailsWith<IllegalArgumentException> {
            TransportContext(null, 9007199254740992L)
        }
    }
}

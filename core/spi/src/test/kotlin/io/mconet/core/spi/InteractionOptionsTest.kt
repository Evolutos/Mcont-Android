// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Instant

/**
 * Checks omitted call options and the three byte ceilings.
 */
class InteractionOptionsTest {
    /**
     * Leaves the mode, policy, ceilings, monitor, and deadline unset.
     */
    @Test
    fun leavesOmittedCallOptionsUnset() {
        val options = InteractionOptions()

        // Null keeps the later default. The policy is not filled in here.
        assertNull(options.mode)
        assertNull(options.components.authorizationHandlers)
        assertNull(options.serviceAccessOverride)
        assertNull(options.policy)
        assertNull(options.maxResponseBodyBytes)
        assertNull(options.maxStreamingErrorBodyBytes)
        assertNull(options.maxFrameBytes)
        assertNull(options.monitor)
        assertNull(options.deadline)
    }

    /**
     * Stores the supplied mode, access, policy, ceilings, monitor, and deadline.
     */
    @Test
    fun storesTheSuppliedCallOptions() {
        val access = ServiceAccess(endpoint = UriValue.absolute("https://api.example/v1"))
        var seen: MonitoringEvent? = null
        val monitor =
            Monitor { event ->
                // The options test only stores the monitor. An event would be recorded unchanged.
                seen = event
            }
        val deadline = Instant.fromEpochMilliseconds(1_700_000_000_000)
        val options =
            InteractionOptions(
                mode = InteractionMode.serverStream,
                serviceAccessOverride = access,
                policy = CompatibilityPolicy.strict,
                maxResponseBodyBytes = 1L,
                maxStreamingErrorBodyBytes = 9007199254740991L,
                maxFrameBytes = 32L,
                monitor = monitor,
                deadline = deadline,
            )

        // The strict policy is the caller's value. The deadline is the supplied instant.
        assertEquals(InteractionMode.serverStream, options.mode)
        assertSame(access, options.serviceAccessOverride)
        assertEquals(CompatibilityPolicy.strict, options.policy)
        assertEquals(1L, options.maxResponseBodyBytes)
        assertEquals(9007199254740991L, options.maxStreamingErrorBodyBytes)
        assertEquals(32L, options.maxFrameBytes)
        assertSame(monitor, options.monitor)
        assertEquals(deadline, options.deadline)
        assertNull(seen)
    }

    /**
     * Rejects a ceiling that is zero, negative, or past the safe-integer span.
     */
    @Test
    fun rejectsACeilingOutsideTheSafeIntegerSpan() {
        val rejected = listOf(0L, -1L, 9007199254740992L)
        for (ceiling in rejected) {
            // Each field has its own message, and none of the messages include the number.
            assertCeiling("The response body limit must be a positive safe integer.") {
                InteractionOptions(maxResponseBodyBytes = ceiling)
            }
            assertCeiling("The streaming error body limit must be a positive safe integer.") {
                InteractionOptions(maxStreamingErrorBodyBytes = ceiling)
            }
            assertCeiling("The frame limit must be a positive safe integer.") {
                InteractionOptions(maxFrameBytes = ceiling)
            }
        }
    }
}

/**
 * Asserts that [build] fails with [message].
 */
private fun assertCeiling(
    message: String,
    build: () -> InteractionOptions,
) {
    // The failure is the ceiling check. The builder does not produce options.
    val failure = assertFailsWith<IllegalArgumentException> { build() }
    assertEquals(message, failure.message)
}

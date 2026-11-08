// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for standard and unknown compatibility strategies.
 */
class CompatibilityPolicyTest {
    /**
     * Exposes the standard strategies with their wire spelling.
     */
    @Test
    fun storesTheStandardStrategies() {
        val strategies =
            listOf(
                CompatibilityPolicy.strict to "strict",
                CompatibilityPolicy.compatible to "compatible",
                CompatibilityPolicy.permissive to "permissive",
            )

        // Each constant keeps its spelling and parses back to itself.
        strategies.forEach { (policy, wire) ->
            assertEquals(wire, policy.value)
            assertEquals(policy, CompatibilityPolicy.parse(wire))
        }
    }

    /**
     * Stores a strategy that is not one of the standard strategies.
     */
    @Test
    fun storesAnUnknownStrategy() {
        val policy = CompatibilityPolicy.parse("vendor.audit")

        // The extension is not changed into the compatible strategy.
        assertEquals("vendor.audit", policy?.value)
        assertNotEquals(CompatibilityPolicy.compatible, policy)
    }

    /**
     * Rejects identifier grammar failures and preserves case.
     */
    @Test
    fun rejectsIllegalStrategyTextAndKeepsCase() {
        // A space is illegal and is not trimmed into the compatible strategy.
        assertNull(CompatibilityPolicy.parse(" compatible"))
        assertFailsWith<IllegalArgumentException> {
            CompatibilityPolicy.of(" ")
        }
        assertNotEquals(CompatibilityPolicy.compatible, CompatibilityPolicy.of("Compatible"))
    }
}

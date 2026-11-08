// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks planned media-type matching.
 */
class MediaTypeMatchTest {
    /**
     * Accepts the same type and subtype while ignoring parameters and case.
     */
    @Test
    fun matchesTheSameTypeAndSubtype() {
        // Parameters and letter case do not change the type or subtype.
        assertTrue(
            matchesPlannedMediaType(
                actualMediaType = "Application/JSON; charset=utf-8",
                primaryMediaType = "application/json",
                structuredSuffix = null,
            ),
        )
        assertTrue(
            matchesPlannedMediaType(
                actualMediaType = " application/json\t",
                primaryMediaType = "application/json",
                structuredSuffix = " ",
            ),
        )
    }

    /**
     * Accepts a non-empty subtype prefix when a suffix is supplied.
     */
    @Test
    fun matchesAStructuredSuffixWithTheSameType() {
        // problem+json keeps the application type and a non-empty prefix.
        assertTrue(
            matchesPlannedMediaType(
                actualMediaType = "application/problem+json",
                primaryMediaType = "application/json",
                structuredSuffix = "JSON",
            ),
        )
    }

    /**
     * Rejects an empty suffix prefix, a different type, and a suffix that was not requested.
     */
    @Test
    fun rejectsSuffixFormsThatDoNotSatisfyThePlan() {
        // +json has no prefix, text is a different type, and no suffix means exact only.
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "application/+json",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
            ),
        )
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "text/problem+json",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
            ),
        )
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "application/problem+json",
                primaryMediaType = "application/json",
                structuredSuffix = null,
            ),
        )
    }

    /**
     * Rejects a value that has no type and subtype.
     */
    @Test
    fun rejectsUnparsableMediaTypes() {
        // A missing slash, a comma-separated list, and an empty value have no single type.
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "application",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
            ),
        )
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "application/json, text/plain",
                primaryMediaType = "application/json",
                structuredSuffix = null,
            ),
        )
        assertFalse(
            matchesPlannedMediaType(
                actualMediaType = "application/json",
                primaryMediaType = "",
                structuredSuffix = "json",
            ),
        )
    }
}

// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for standard and unknown [ErrorCategory] values.
 */
class ErrorCategoryTest {
    /**
     * Exposes every standard category with its wire spelling.
     */
    @Test
    fun storesTheStandardCategories() {
        val categories =
            listOf(
                ErrorCategory.invalidRequest to "invalid_request",
                ErrorCategory.invalidComponentConfiguration to "invalid_component_configuration",
                ErrorCategory.unsupportedFeature to "unsupported_feature",
                ErrorCategory.authentication to "authentication",
                ErrorCategory.permission to "permission",
                ErrorCategory.rateLimit to "rate_limit",
                ErrorCategory.contentFilter to "content_filter",
                ErrorCategory.contextLength to "context_length",
                ErrorCategory.timeout to "timeout",
                ErrorCategory.cancelled to "cancelled",
                ErrorCategory.network to "network",
                ErrorCategory.serialization to "serialization",
                ErrorCategory.deserialization to "deserialization",
                ErrorCategory.protocol to "protocol",
                ErrorCategory.modelService to "model_service",
                ErrorCategory.unknown to "unknown",
            )

        // Each constant keeps its spelling and parses back to itself.
        categories.forEach { (category, wire) ->
            assertEquals(wire, category.value)
            assertEquals(category, ErrorCategory.parse(wire))
        }
    }

    /**
     * Stores a category that is not in the standard vocabulary.
     */
    @Test
    fun storesAnUnknownCategory() {
        val category = ErrorCategory.parse("vendor.custom-category")

        // The extension is not collapsed to the unknown constant.
        assertEquals("vendor.custom-category", category?.value)
        assertNotEquals(ErrorCategory.unknown, category)
    }

    /**
     * Rejects identifier grammar failures and preserves case.
     */
    @Test
    fun rejectsIllegalCategoryTextAndKeepsCase() {
        // A space is illegal for every category, including the standard names.
        assertNull(ErrorCategory.parse("invalid request"))
        assertFailsWith<IllegalArgumentException> {
            ErrorCategory.of(" ")
        }

        // Different case is legal and is not the standard constant.
        assertNotEquals(ErrorCategory.unknown, ErrorCategory.of("Unknown"))
    }
}

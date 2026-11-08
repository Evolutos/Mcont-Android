// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Behavioral checks for [UriValue] absolute and relative forms.
 *
 * The cases keep the original text and reject a form that disagrees with it.
 */
class UriValueTest {
    /**
     * Preserves accepted absolute and relative references without rewriting them.
     */
    @Test
    fun distinguishesAbsoluteAndRelativeReferences() {
        val samples =
            listOf(
                "https://example.invalid/models?x=1#result",
                "urn:example:model%20name",
                "mailto:user@example.invalid",
            )

        // A scheme selects the absolute form and the stored text is unchanged.
        samples.forEach { sample ->
            val parsed = UriValue.parse(sample)
            assertIs<UriValue.Absolute>(parsed)
            assertEquals(sample, parsed.value)
            assertEquals(parsed, UriValue.absolute(sample))
        }

        val relativeSamples =
            listOf(
                "",
                "../models?x=1#result",
                "//example.invalid/models",
                "?query=value",
                "#fragment",
            )

        // Text without a scheme selects the relative form, including empty text.
        relativeSamples.forEach { sample ->
            val parsed = UriValue.parse(sample)
            assertIs<UriValue.Relative>(parsed)
            assertEquals(sample, parsed.value)
            assertEquals(parsed, UriValue.relative(sample))
        }
    }

    /**
     * Rejects a factory whose form does not match the text.
     */
    @Test
    fun rejectsAFormThatDisagreesWithTheText() {
        // A path is not absolute, and an absolute URI is not relative.
        assertNull(relativeOrNull("https://example.invalid/models"))
        assertFailsWith<IllegalArgumentException> {
            UriValue.absolute("../models")
        }
        assertFailsWith<IllegalArgumentException> {
            UriValue.relative("https://example.invalid/models")
        }
        assertIs<UriValue.Absolute>(UriValue.parse("first:segment/path"))
        assertFailsWith<IllegalArgumentException> {
            UriValue.relative("first:segment/path")
        }
    }

    /**
     * Rejects text that is not a URI reference.
     */
    @Test
    fun rejectsIllegalUriText() {
        val samples =
            listOf(
                "1https://example.invalid",
                "models with spaces",
                "models\u0000invalid",
                "模型",
                "models\\windows",
                "models%",
                "models%2",
                "models%GG",
                "models#first#second",
            )

        // Illegal text is not repaired into either form.
        samples.forEach { sample ->
            assertNull(UriValue.parse(sample))
        }
    }
}

/**
 * Returns a relative reference, or `null` when [value] is not relative.
 *
 * The helper lets the test observe a disagreed form without catching the
 * absolute factory's exception.
 */
private fun relativeOrNull(value: String): UriValue.Relative? {
    // parse selects the form. Only a relative result is returned.
    val parsed = UriValue.parse(value)
    return parsed as? UriValue.Relative
}

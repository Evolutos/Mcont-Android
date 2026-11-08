// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for [OpenIdentifier] grammar and identity.
 *
 * Each case uses the public factories only. The tests cover case identity,
 * whitespace, namespace separators, and the Unicode code-point length limit.
 */
class OpenIdentifierTest {
    /**
     * Accepts ordinary, hyphenated, and non-ASCII identifiers unchanged.
     *
     * The stored text must be the candidate itself so a later comparison cannot
     * observe a trimmed or rewritten value.
     */
    @Test
    fun acceptsOpenIdentifiersWithoutRewritingThem() {
        val candidates =
            listOf(
                "conversation",
                "task.input.conversation",
                "vendor.custom-kind_v2",
                "openai.chat.completions",
                "扩展.文本",
            )

        // Each candidate is a distinct legal identity and must round-trip.
        candidates.forEach { candidate ->
            val parsed = OpenIdentifier.parse(candidate)
            assertEquals(candidate, parsed?.value)
            assertEquals(parsed, OpenIdentifier.of(candidate))
        }
    }

    /**
     * Treats differing case as a different identifier.
     *
     * Equality is the wrapped text, so the factory must not lowercase either side.
     */
    @Test
    fun distinguishesCase() {
        val lower = OpenIdentifier.of("message.user")
        val upper = OpenIdentifier.of("Message.User")

        // Same text is equal across instances. Different case stays unequal.
        assertEquals(OpenIdentifier.of("message.user"), lower)
        assertNotEquals(lower, upper)
        assertEquals("Message.User", upper.value)
    }

    /**
     * Rejects empty text, surrounding whitespace, and embedded whitespace.
     *
     * Rejection must not trim the candidate into a different legal identifier.
     */
    @Test
    fun rejectsBlankAndWhitespace() {
        val candidates = listOf("", " ", "\t", " message.user", "message.user ", "message. user")

        // Every candidate is illegal, including those that would become legal after trim.
        candidates.forEach { candidate ->
            assertNull(OpenIdentifier.parse(candidate))
            assertFailsWith<IllegalArgumentException> {
                OpenIdentifier.of(candidate)
            }
        }
    }

    /**
     * Measures the length limit in Unicode code points.
     *
     * A supplementary character is one code point even though it occupies two
     * UTF-16 code units. The boundary is 128 accepted and 129 rejected.
     */
    @Test
    fun measuresLengthInCodePoints() {
        val maximumBasic = "a".repeat(OpenIdentifier.MAX_CODE_POINTS)
        val overlongBasic = "a".repeat(OpenIdentifier.MAX_CODE_POINTS + 1)
        val maximumSupplementary = "😀".repeat(OpenIdentifier.MAX_CODE_POINTS)
        val overlongSupplementary = "😀".repeat(OpenIdentifier.MAX_CODE_POINTS + 1)

        // The same numeric limit applies to BMP text and supplementary characters.
        assertEquals(maximumBasic, OpenIdentifier.parse(maximumBasic)?.value)
        assertNull(OpenIdentifier.parse(overlongBasic))
        assertEquals(OpenIdentifier.MAX_CODE_POINTS, maximumSupplementary.codePointCount(0, maximumSupplementary.length))
        assertEquals(maximumSupplementary, OpenIdentifier.parse(maximumSupplementary)?.value)
        assertNull(OpenIdentifier.parse(overlongSupplementary))
    }

    /**
     * Rejects an empty namespace segment.
     *
     * A leading, trailing, or repeated period would create a segment with no
     * name, so the whole identifier is rejected.
     */
    @Test
    fun rejectsEmptyNamespaceSegments() {
        val candidates = listOf(".message", "message.", "message..user", ".")

        // The separator is legal only between non-empty segments.
        candidates.forEach { candidate ->
            assertNull(OpenIdentifier.parse(candidate))
        }
    }

    /**
     * Rejects Unicode control and format characters.
     *
     * These characters are category `C`. They must not be accepted as invisible
     * differences between otherwise equal identifiers.
     */
    @Test
    fun rejectsControlAndFormatCharacters() {
        val candidates = listOf("message\u0000user", "message\u200Buser", "message\u00A0user")

        // Control, zero-width format, and non-breaking space all fail closed.
        candidates.forEach { candidate ->
            assertNull(OpenIdentifier.parse(candidate))
        }
    }
}

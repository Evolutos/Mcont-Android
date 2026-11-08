// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Case-sensitive identifier that applications and integrations may extend.
 *
 * The wrapped text is the identity. Construction rejects values that fail the
 * open-identifier grammar and does not trim, lowercase, or otherwise rewrite
 * the caller's text. Standard pipeline names and unknown extension names use
 * the same type once they pass that grammar.
 *
 * A value is legal only when all of the following hold:
 * - the text is non-empty and contains at most [MAX_CODE_POINTS] Unicode code points
 * - no code point is whitespace or Unicode general category `C`
 * - period-separated segments are all non-empty, so leading, trailing, and
 *   repeated periods are rejected
 * - hyphens and other non-whitespace characters outside category `C` are kept
 */
@JvmInline
value class OpenIdentifier private constructor(
    val value: String,
) {
    /**
     * Factories and the shared length limit for [OpenIdentifier].
     *
     * Callers that already trust a literal use [of]. Callers that must accept
     * untrusted text use [parse] and handle a rejected value themselves.
     */
    companion object {
        /**
         * Maximum identifier length, counted in Unicode code points.
         *
         * Supplementary characters count as one position so the limit matches
         * across the JVM and the Web SDK.
         */
        const val MAX_CODE_POINTS: Int = 128

        /**
         * Wraps [value] after confirming it is a legal open identifier.
         *
         * @throws IllegalArgumentException when [value] fails [parse].
         */
        fun of(value: String): OpenIdentifier {
            // Known literals must not be stored in a rejected form. parse owns
            // the grammar so this factory cannot drift from untrusted parsing.
            val parsed = parse(value)
            requireNotNull(parsed) { "The value is not an open identifier." }
            return parsed
        }

        /**
         * Returns an identifier for [candidate], or `null` when it is not legal.
         *
         * The candidate is not trimmed or normalized. A `null` result means the
         * caller must reject the input at its own trust boundary.
         */
        fun parse(candidate: String): OpenIdentifier? {
            // Empty text has no identity and cannot form a namespace segment.
            if (candidate.isEmpty()) {
                return null
            }

            // Walk code points once so length and character class share one
            // boundary. UTF-16 code units would under-count supplementary characters.
            var offset = 0
            var codePointCount = 0
            while (offset < candidate.length) {
                val codePoint = candidate.codePointAt(offset)
                if (isDisallowedCodePoint(codePoint)) {
                    return null
                }
                codePointCount += 1
                if (codePointCount > MAX_CODE_POINTS) {
                    return null
                }
                offset += Character.charCount(codePoint)
            }

            // Periods are namespace separators. Every segment must contain text,
            // which rejects a leading, trailing, or doubled separator.
            val segments = candidate.split(SEGMENT_SEPARATOR)
            if (segments.any { segment -> segment.isEmpty() }) {
                return null
            }

            return OpenIdentifier(candidate)
        }

        /**
         * Returns whether [codePoint] is whitespace or Unicode category `C`.
         *
         * Category `C` covers control, format, surrogate, private-use, and
         * unassigned characters. Whitespace includes breaking and non-breaking
         * space separators so the value cannot hide a different identity.
         */
        private fun isDisallowedCodePoint(codePoint: Int): Boolean {
            // Java treats non-breaking spaces as space characters but not as
            // whitespace. Both checks are required to reject the full space set.
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                return true
            }
            // getType returns the general category as an Int. The Character
            // constants are bytes, so they are widened before the comparison.
            val category = Character.getType(codePoint)
            return category == Character.CONTROL.toInt() ||
                category == Character.FORMAT.toInt() ||
                category == Character.SURROGATE.toInt() ||
                category == Character.PRIVATE_USE.toInt() ||
                category == Character.UNASSIGNED.toInt()
        }
    }
}

/**
 * Namespace separator used by [OpenIdentifier].
 *
 * The separator is a single period so `openai.chat.completions` stays legal
 * while an empty segment stays illegal.
 */
private const val SEGMENT_SEPARATOR: Char = '.'

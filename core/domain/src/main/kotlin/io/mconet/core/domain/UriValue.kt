// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * URI reference that keeps the caller's original text.
 *
 * [Absolute] and [Relative] are different forms. The form is derived from the
 * text and must agree with it: a scheme makes a reference absolute, and a
 * reference without a scheme is relative. Construction does not resolve,
 * encode, or rewrite the text. Service-endpoint policy, including scheme
 * allowlists and the rejection of userinfo, is not part of this type.
 */
sealed interface UriValue {
    /**
     * Original URI reference text.
     *
     * The text is the identity. It is not normalized.
     */
    val value: String

    /**
     * Parses [value] into the absolute or relative form that its grammar requires.
     *
     * Returns `null` when the text is not a URI reference. A scheme selects
     * [Absolute]. Text without a scheme selects [Relative] unless the first
     * path segment contains a colon.
     */
    companion object {
        /**
         * Returns the reference for [value], or `null` when it is illegal.
         */
        fun parse(value: String): UriValue? {
            // Syntax is shared. The form is selected only after the text is known
            // to be a URI reference.
            if (!isUriReferenceSyntax(value)) {
                return null
            }
            if (ABSOLUTE_SCHEME.containsMatchIn(value)) {
                return Absolute(value)
            }
            // RFC 3986 forbids a colon in the first segment of a relative path.
            // Network-path, query-only, and fragment-only forms are exempt.
            if (relativeFirstPathSegmentContainsColon(value)) {
                return null
            }
            return Relative(value)
        }

        /**
         * Returns an absolute reference.
         *
         * @throws IllegalArgumentException when [value] is not an absolute URI.
         */
        fun absolute(value: String): Absolute {
            // A relative reference must not be labeled absolute.
            val parsed = parse(value)
            require(parsed is Absolute) { "The value is not an absolute URI." }
            return parsed
        }

        /**
         * Returns a relative reference.
         *
         * @throws IllegalArgumentException when [value] is not a relative reference.
         */
        fun relative(value: String): Relative {
            // An absolute URI must not be labeled relative.
            val parsed = parse(value)
            require(parsed is Relative) { "The value is not a relative URI." }
            return parsed
        }
    }

    /**
     * Absolute URI, including its scheme.
     *
     * [value] is the original text. The type does not expose a platform URL.
     * The constructor is module-internal so this file's parser can select the
     * form. Other modules construct values only through [UriValue.absolute] and
     * [UriValue.parse].
     */
    class Absolute internal constructor(
        override val value: String,
    ) : UriValue {
        init {
            // Re-check the form so a same-module caller cannot store a relative
            // reference or illegal text in the absolute type.
            require(isUriReferenceSyntax(value) && ABSOLUTE_SCHEME.containsMatchIn(value)) {
                "The value is not an absolute URI."
            }
        }

        /**
         * Compares absolute URIs by their original text.
         */
        override fun equals(other: Any?): Boolean {
            // A relative reference with the same characters is not equal, and
            // the text is not normalized before comparison.
            if (other !is Absolute) {
                return false
            }
            return value == other.value
        }

        /**
         * Hashes the original absolute text.
         */
        override fun hashCode(): Int {
            // The hash is the text hash because the absolute form is already
            // distinguished by the class in equals.
            return value.hashCode()
        }

        /**
         * Returns a structural description of the original text.
         */
        override fun toString(): String {
            // The description is diagnostic text, not a resolved platform URL.
            return "Absolute(value=$value)"
        }
    }

    /**
     * Relative URI reference, which has no scheme.
     *
     * The empty string is a relative reference. [value] is the original text.
     * The constructor is module-internal so this file's parser can select the
     * form. Other modules construct values only through [UriValue.relative] and
     * [UriValue.parse].
     */
    class Relative internal constructor(
        override val value: String,
    ) : UriValue {
        init {
            // Re-check the form so a same-module caller cannot store an absolute
            // URI or a colon in the first relative path segment.
            require(
                isUriReferenceSyntax(value) &&
                    !ABSOLUTE_SCHEME.containsMatchIn(value) &&
                    !relativeFirstPathSegmentContainsColon(value),
            ) {
                "The value is not a relative URI."
            }
        }

        /**
         * Compares relative references by their original text.
         */
        override fun equals(other: Any?): Boolean {
            // Equality stays inside the relative form so an absolute URI cannot
            // compare equal by character coincidence.
            if (other !is Relative) {
                return false
            }
            return value == other.value
        }

        /**
         * Hashes the original relative text.
         */
        override fun hashCode(): Int {
            // The hash is the text hash. The relative class keeps it distinct
            // from an absolute URI in equals.
            return value.hashCode()
        }

        /**
         * Returns a structural description of the original text.
         */
        override fun toString(): String {
            // The description is diagnostic text and does not resolve the reference.
            return "Relative(value=$value)"
        }
    }
}

/**
 * Characters permitted in an RFC 3986 URI reference before percent-encoding checks.
 *
 * The class is ASCII. Unicode, spaces, and backslashes are outside it.
 */
private val URI_CHARACTERS: Regex =
    Regex("^[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]*$")

/**
 * Scheme and its required colon at the start of an absolute URI.
 */
private val ABSOLUTE_SCHEME: Regex = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

/**
 * Percent sign that is not the start of two hexadecimal digits.
 */
private val INVALID_PERCENT_ENCODING: Regex = Regex("%(?![A-Fa-f0-9]{2})")

/**
 * Returns whether [value] has the shared URI reference syntax.
 *
 * The check does not decide absolute or relative. It rejects characters outside
 * the ASCII set, a backslash, a broken percent escape, and a second fragment.
 */
private fun isUriReferenceSyntax(value: String): Boolean {
    // The allowlist already excludes backslash. The explicit check records that
    // platform path separators are not URI characters.
    if (!URI_CHARACTERS.matches(value) || value.contains('\\')) {
        return false
    }
    // A percent must introduce exactly two hex digits. A second hash is a second fragment.
    return !INVALID_PERCENT_ENCODING.containsMatchIn(value) && value.count { it == '#' } <= 1
}

/**
 * Returns whether a relative reference has a colon in its first path segment.
 *
 * [value] has already failed the absolute-scheme test. Network-path, absolute-path,
 * query-only, and fragment-only references do not use a path-noscheme segment.
 */
private fun relativeFirstPathSegmentContainsColon(value: String): Boolean {
    // These forms have no first relative path segment to inspect.
    if (value.startsWith("/") || value.startsWith("?") || value.startsWith("#")) {
        return false
    }
    // Later colons in the query or fragment are not part of the first path segment.
    val queryIndex = value.indexOf('?')
    val fragmentIndex = value.indexOf('#')
    val pathEnd =
        listOf(queryIndex, fragmentIndex)
            .filter { index -> index >= 0 }
            .minOrNull()
            ?: value.length
    val path = value.substring(0, pathEnd)
    val firstSegment = path.substringBefore('/')
    return firstSegment.contains(':')
}

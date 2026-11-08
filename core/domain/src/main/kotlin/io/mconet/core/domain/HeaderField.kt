// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One header occurrence.
 *
 * [name] is stored in lowercase so comparison does not depend on the caller's
 * capitalization. [value] keeps the supplied text, including spaces, and is not
 * trimmed. A name or value containing CR or LF is rejected. Repeated names are
 * separate occurrences; this type does not join them.
 */
class HeaderField private constructor(
    val name: String,
    val value: String,
) {
    /**
     * Compares the lowercase name and the original value.
     */
    override fun equals(other: Any?): Boolean {
        // Two occurrences match only when both the normalized name and the
        // verbatim value are the same. Order of a surrounding list is separate.
        if (other !is HeaderField) {
            return false
        }
        return name == other.name && value == other.value
    }

    /**
     * Hashes the lowercase name and the original value.
     */
    override fun hashCode(): Int {
        // The hash follows the same two fields as equality.
        return java.util.Objects.hash(name, value)
    }

    /**
     * Returns the lowercase name and the original value.
     */
    override fun toString(): String {
        // The text identifies this one occurrence. It does not join duplicates.
        return "HeaderField(name=$name, value=$value)"
    }

    /**
     * Builds one header occurrence.
     */
    companion object {
        /**
         * Returns a field whose name is lowercase and whose value is unchanged.
         *
         * @throws IllegalArgumentException when [name] is not a header token or
         * either side contains CR or LF.
         */
        fun of(
            name: String,
            value: String,
        ): HeaderField {
            // Line breaks in either side would split one field into another field.
            require(!containsLineBreak(name) && !containsLineBreak(value)) {
                "A header name or value contains a line break."
            }
            val normalizedName = name.lowercase()
            require(HEADER_NAME.matches(normalizedName)) {
                "A header name is not a token."
            }
            return HeaderField(normalizedName, value)
        }
    }
}

/**
 * Lowercase HTTP token used as a header name.
 *
 * The caller’s capitalization is folded before this pattern is applied.
 */
private val HEADER_NAME: Regex = Regex("^[!#\$%&'*+\\-.^_`|~0-9a-z]+$")

/**
 * Returns whether [value] contains CR or LF.
 */
private fun containsLineBreak(value: String): Boolean {
    // Either break is enough to reject the field. Other characters stay.
    return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0
}

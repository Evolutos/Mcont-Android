// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One query occurrence before percent-encoding.
 *
 * [name] stays case-sensitive. [value] keeps the supplied text and is not
 * trimmed or encoded. A name or value containing CR or LF is rejected.
 * Repeated names remain separate occurrences.
 */
class QueryField private constructor(
    val name: String,
    val value: String,
) {
    /**
     * Compares the original name and value.
     */
    override fun equals(other: Any?): Boolean {
        // Case differences in the name are different occurrences.
        if (other !is QueryField) {
            return false
        }
        return name == other.name && value == other.value
    }

    /**
     * Hashes the original name and value.
     */
    override fun hashCode(): Int {
        // The hash follows the same two fields as equality.
        return java.util.Objects.hash(name, value)
    }

    /**
     * Returns the original name and value.
     */
    override fun toString(): String {
        // The text is this one occurrence before encoding.
        return "QueryField(name=$name, value=$value)"
    }

    /**
     * Builds one query occurrence.
     */
    companion object {
        /**
         * Returns a field that keeps [name] and [value] unchanged.
         *
         * @throws IllegalArgumentException when either side contains CR or LF.
         */
        fun of(
            name: String,
            value: String,
        ): QueryField {
            // A line break is rejected before the transport encodes the query.
            require(!containsQueryLineBreak(name) && !containsQueryLineBreak(value)) {
                "A query name or value contains a line break."
            }
            return QueryField(name, value)
        }
    }
}

/**
 * Returns whether [value] contains CR or LF.
 */
private fun containsQueryLineBreak(value: String): Boolean {
    // Either break rejects the occurrence. Other characters, including spaces, stay.
    return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0
}

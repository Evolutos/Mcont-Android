// Copyright © 2026 Mcont.

package io.mconet.core.domain

import java.math.BigDecimal

/**
 * JSON value stored as one of the six JSON forms.
 *
 * Numbers are canonical decimal text, not binary floating-point values.
 * Construction rejects non-finite numbers and negative zero. Arrays and objects
 * copy their public collections into unmodifiable snapshots. Object members keep
 * the insertion order of their first occurrence; a repeated name keeps that
 * position and replaces the value, matching `JSON.parse`.
 *
 * The type does not parse a JSON document and does not serialize one. Those
 * steps belong to the JSON codec. Callers build values with the nested factories.
 */
sealed interface JsonValue {
    /**
     * JSON `null`.
     *
     * There is one instance because null has no additional identity.
     */
    data object Null : JsonValue

    /**
     * JSON boolean.
     *
     * [value] is the boolean itself. The type does not accept numeric stand-ins.
     */
    data class BooleanValue(
        val value: Boolean,
    ) : JsonValue

    /**
     * JSON string.
     *
     * [value] keeps the original Unicode text, including the empty string.
     * Construction does not trim or escape it.
     */
    data class StringValue(
        val value: String,
    ) : JsonValue

    /**
     * JSON number stored as canonical decimal text.
     *
     * The canonical form has no exponent, no positive sign, and no trailing
     * zeros that do not change the value. `1`, `1.0`, and `1e0` are the same
     * value. Negative zero is rejected because JSON encoding would erase its sign.
     */
    class NumberValue private constructor(
        val canonical: String,
    ) : JsonValue {
        /**
         * Compares numbers by their canonical decimal text.
         *
         * Literals that canonicalize to the same text are the same number.
         */
        override fun equals(other: Any?): Boolean {
            // The raw literal is not retained, so equality cannot see exponent
            // spelling or trailing zeros that were removed at construction.
            if (other !is NumberValue) {
                return false
            }
            return canonical == other.canonical
        }

        /**
         * Hashes the canonical decimal text.
         */
        override fun hashCode(): Int {
            // The hash matches equals and does not depend on the original literal.
            return canonical.hashCode()
        }

        /**
         * Returns a structural description of the canonical decimal.
         */
        override fun toString(): String {
            // The description is not JSON text. Encoding belongs to the codec.
            return "NumberValue(canonical=$canonical)"
        }

        /**
         * Factories that accept a JSON number literal or a finite JVM number.
         *
         * Literal parsing is the source of the canonical text. JVM numeric
         * overloads convert to a literal only after rejecting non-finite values
         * and negative zero.
         */
        companion object {
            /**
             * Returns the number for a JSON literal, or `null` when it is illegal.
             *
             * The literal must match the JSON number grammar. Leading zeros, a
             * leading plus, and a missing fraction digit are rejected rather than
             * repaired.
             */
            fun parse(literal: String): NumberValue? {
                // Canonicalization owns the grammar and the negative-zero rule.
                // A null result leaves the caller's literal unchanged.
                val canonical = canonicalJsonNumber(literal) ?: return null
                return NumberValue(canonical)
            }

            /**
             * Wraps a JSON number literal.
             *
             * @throws IllegalArgumentException when [literal] fails [parse].
             */
            fun of(literal: String): NumberValue {
                // Trusted literals use the same grammar as untrusted parsing.
                val parsed = parse(literal)
                requireNotNull(parsed) { "The value is not a JSON number." }
                return parsed
            }

            /**
             * Wraps an integer without changing its decimal value.
             *
             * The integer is rendered with [Long.toString], which is already a
             * JSON integer literal, and then stored in canonical form.
             */
            fun of(value: Long): NumberValue {
                // Long text cannot be non-finite or negative zero. Parsing still
                // applies the shared canonical form.
                val parsed = parse(value.toString())
                requireNotNull(parsed) { "The value is not a JSON number." }
                return parsed
            }

            /**
             * Wraps a 32-bit integer by widening it to a [Long].
             *
             * Widening does not change the decimal digits.
             */
            fun of(value: Int): NumberValue {
                // Delegate so integer widths cannot grow a second canonical rule.
                return of(value.toLong())
            }

            /**
             * Wraps a finite binary floating-point value.
             *
             * The stored text is the canonical decimal of [Double.toString],
             * which is the shortest round-trip literal. It is not the exact
             * binary fraction. Non-finite values and negative zero are rejected.
             *
             * @throws IllegalArgumentException when [value] is non-finite or negative zero.
             */
            fun of(value: Double): NumberValue {
                // JSON cannot encode NaN or the infinities without changing them
                // to null, so they are rejected before a literal is produced.
                require(value.isFinite()) { "JSON numbers must be finite." }
                // Negative zero compares equal to zero and would be written as 0.
                require(!isNegativeZero(value)) { "JSON numbers reject negative zero." }
                val parsed = parse(value.toString())
                requireNotNull(parsed) { "The value is not a JSON number." }
                return parsed
            }
        }
    }

    /**
     * JSON array whose elements are an unmodifiable snapshot.
     *
     * The snapshot is taken at construction. Later mutation of the caller's
     * list does not change this value. Nested values are immutable, so a shallow
     * copy of the list preserves the whole array.
     */
    class ArrayValue private constructor(
        val values: List<JsonValue>,
    ) : JsonValue {
        /**
         * Compares arrays by element order and element value.
         *
         * Identity of the list object is not part of the comparison.
         */
        override fun equals(other: Any?): Boolean {
            // Another array is equal only when its snapshot contains the same
            // values in the same order.
            if (other !is ArrayValue) {
                return false
            }
            return values == other.values
        }

        /**
         * Hashes the element snapshot.
         *
         * The hash uses the same list equality as [equals].
         */
        override fun hashCode(): Int {
            // List hash already combines order and nested hashes.
            return values.hashCode()
        }

        /**
         * Returns a structural description that includes the element snapshot.
         */
        override fun toString(): String {
            // Debugging text is not JSON encoding. The codec owns wire text.
            return "ArrayValue(values=$values)"
        }

        /**
         * Copies [values] into an array snapshot.
         */
        companion object {
            /**
             * Returns an array containing a copy of [values].
             *
             * An empty list is a legal JSON array.
             */
            fun of(values: List<JsonValue>): ArrayValue {
                // copyOf rejects later writes and does not retain the caller's list.
                return ArrayValue(java.util.List.copyOf(values))
            }
        }
    }

    /**
     * JSON object whose members keep first-seen insertion order.
     *
     * [members] is an unmodifiable snapshot. A repeated name does not create a
     * second member: the original position stays, and the later value replaces
     * the earlier one.
     */
    class ObjectValue private constructor(
        val members: List<Pair<String, JsonValue>>,
        private val byName: Map<String, JsonValue>,
    ) : JsonValue {
        /**
         * Returns the value stored for [name], or `null` when the name is absent.
         *
         * Lookup uses the collapsed member map, so a replaced duplicate is visible
         * under the original name.
         */
        operator fun get(name: String): JsonValue? {
            // Absence is null rather than an exception because missing JSON
            // members are ordinary data, not a failed construction.
            return byName[name]
        }

        /**
         * Compares objects by member order, name, and value.
         */
        override fun equals(other: Any?): Boolean {
            // Order is observable, so two objects with the same names in a
            // different order are different values.
            if (other !is ObjectValue) {
                return false
            }
            return members == other.members
        }

        /**
         * Hashes the ordered member snapshot.
         */
        override fun hashCode(): Int {
            // The lookup map is derived from members and must not change the hash.
            return members.hashCode()
        }

        /**
         * Returns a structural description of the ordered members.
         */
        override fun toString(): String {
            // The description is for diagnostics. It is not a JSON document.
            return "ObjectValue(members=$members)"
        }

        /**
         * Builds an object snapshot from an ordered member list.
         */
        companion object {
            /**
             * Returns an object that copies [members] in iteration order.
             *
             * The first occurrence of a name fixes its position. A later pair
             * with the same name replaces the value and does not append another
             * member. An empty list is a legal JSON object.
             */
            fun of(members: List<Pair<String, JsonValue>>): ObjectValue {
                // LinkedHashMap keeps the first insertion position and lets a
                // later write replace the value in place.
                val ordered = LinkedHashMap<String, JsonValue>()
                members.forEach { (name, value) ->
                    ordered[name] = value
                }
                val snapshot = ordered.entries.map { (name, value) -> name to value }
                return ObjectValue(
                    java.util.List.copyOf(snapshot),
                    java.util.Collections.unmodifiableMap(ordered),
                )
            }
        }
    }
}

/**
 * JSON number grammar from RFC 8259, without surrounding whitespace.
 *
 * A leading zero is legal only for the integer part `0`. The fraction and
 * exponent are optional, and a fraction must contain at least one digit.
 */
private val JSON_NUMBER_LITERAL: Regex =
    Regex("^-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?$")

/**
 * Canonical decimal text for zero.
 *
 * Positive zero always uses this form. Negative zero never reaches it.
 */
private const val CANONICAL_ZERO: String = "0"

/**
 * Sign that marks a negative JSON number literal.
 */
private const val NEGATIVE_SIGN: String = "-"

/**
 * Returns the canonical decimal for [literal], or `null` when it is not a
 * portable JSON number.
 *
 * The result has no exponent and no trailing zeros that do not change the
 * value. Negative zero returns `null`.
 */
private fun canonicalJsonNumber(literal: String): String? {
    // Reject grammar that BigDecimal would otherwise accept, including leading
    // zeros, a leading plus, and a dangling decimal point.
    if (!JSON_NUMBER_LITERAL.matches(literal)) {
        return null
    }

    // An oversized exponent is not a usable decimal. Fail closed instead of
    // storing the raw literal.
    val decimal =
        try {
            BigDecimal(literal)
        } catch (_: NumberFormatException) {
            return null
        }

    // Zero is canonical only when the literal did not carry a minus sign.
    // BigDecimal itself does not preserve negative zero.
    if (decimal.compareTo(BigDecimal.ZERO) == 0) {
        if (literal.startsWith(NEGATIVE_SIGN)) {
            return null
        }
        return CANONICAL_ZERO
    }

    // Drop scale that does not change the number, then avoid exponent text so
    // the stored form is a plain decimal.
    return decimal.stripTrailingZeros().toPlainString()
}

/**
 * Returns whether [value] is floating-point negative zero.
 *
 * Numeric comparison treats negative zero as zero, so the sign bit has to be
 * read from the raw representation.
 */
private fun isNegativeZero(value: Double): Boolean {
    // Only a zero with the sign bit set is the rejected JSON number.
    return value == 0.0 && value.toBits() == (-0.0).toBits()
}

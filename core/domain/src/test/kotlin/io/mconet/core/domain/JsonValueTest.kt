// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Behavioral checks for the six [JsonValue] forms.
 *
 * The cases cover canonical numbers, rejection of non-finite values and
 * negative zero, insertion order, and collection snapshots.
 */
class JsonValueTest {
    /**
     * Builds one value of each JSON form and reads it back unchanged.
     */
    @Test
    fun storesSixJsonForms() {
        val nullValue = JsonValue.Null
        val booleanValue = JsonValue.BooleanValue(true)
        val stringValue = JsonValue.StringValue(" a ")
        val numberValue = JsonValue.NumberValue.of(1L)
        val arrayValue = JsonValue.ArrayValue.of(listOf(stringValue))
        val objectValue = JsonValue.ObjectValue.of(listOf("k" to booleanValue))

        // Each form keeps the value supplied at construction.
        assertEquals(JsonValue.Null, nullValue)
        assertEquals(true, booleanValue.value)
        assertEquals(" a ", stringValue.value)
        assertEquals("1", numberValue.canonical)
        assertEquals(listOf(stringValue), arrayValue.values)
        assertEquals(booleanValue, objectValue["k"])
    }

    /**
     * Canonicalizes equivalent literals onto one decimal form.
     *
     * Exponents and trailing zeros must not remain as distinct identities.
     */
    @Test
    fun canonicalizesDecimalText() {
        // These literals are the same JSON number after canonicalization.
        assertEquals("1", JsonValue.NumberValue.of("1").canonical)
        assertEquals("1", JsonValue.NumberValue.of("1.0").canonical)
        assertEquals("1", JsonValue.NumberValue.of("1e0").canonical)
        assertEquals("10", JsonValue.NumberValue.of("1e1").canonical)
        assertEquals("1.5", JsonValue.NumberValue.of("1.50").canonical)
        assertEquals("0", JsonValue.NumberValue.of("0.0").canonical)
        assertEquals("0", JsonValue.NumberValue.of("0e1").canonical)
        assertEquals("-1.2", JsonValue.NumberValue.of("-1.20").canonical)
        assertEquals(JsonValue.NumberValue.of("1.0"), JsonValue.NumberValue.of(1))
        assertEquals(JsonValue.NumberValue.of("1"), JsonValue.NumberValue.of(1.0))
    }

    /**
     * Rejects literals that are not JSON numbers.
     *
     * The factory must not repair leading zeros, a leading plus, or missing digits.
     */
    @Test
    fun rejectsIllegalNumberLiterals() {
        val literals = listOf("", "01", "+1", "1.", ".1", "NaN", "Infinity", "-Infinity", "1e")

        // Illegal grammar is absence from parse and a failure from of.
        literals.forEach { literal ->
            assertNull(JsonValue.NumberValue.parse(literal))
            assertFailsWith<IllegalArgumentException> {
                JsonValue.NumberValue.of(literal)
            }
        }
    }

    /**
     * Rejects non-finite doubles and every negative-zero spelling.
     */
    @Test
    fun rejectsNonFiniteNumbersAndNegativeZero() {
        // Binary non-finite values have no portable JSON encoding.
        assertFailsWith<IllegalArgumentException> { JsonValue.NumberValue.of(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { JsonValue.NumberValue.of(Double.POSITIVE_INFINITY) }
        assertFailsWith<IllegalArgumentException> { JsonValue.NumberValue.of(Double.NEGATIVE_INFINITY) }
        assertFailsWith<IllegalArgumentException> { JsonValue.NumberValue.of(-0.0) }

        // Literal negative zero is rejected even when the digits compare equal to zero.
        listOf("-0", "-0.0", "-0e1", "-0.00").forEach { literal ->
            assertNull(JsonValue.NumberValue.parse(literal))
        }
    }

    /**
     * Copies an array so later writes to the source list are invisible.
     */
    @Test
    fun copiesArrayElementsAtConstruction() {
        val source = mutableListOf<JsonValue>(JsonValue.StringValue("a"))
        val arrayValue = JsonValue.ArrayValue.of(source)

        // Mutation after the snapshot must not append an element.
        source.add(JsonValue.StringValue("b"))
        assertEquals(listOf(JsonValue.StringValue("a")), arrayValue.values)
        assertFailsWith<UnsupportedOperationException> {
            addToPlatformList(arrayValue.values, JsonValue.Null)
        }
    }

    /**
     * Preserves first-seen member order and keeps the last value of a repeated name.
     */
    @Test
    fun preservesObjectOrderAndLastDuplicateValue() {
        val objectValue =
            JsonValue.ObjectValue.of(
                listOf(
                    "b" to JsonValue.StringValue("1"),
                    "a" to JsonValue.StringValue("2"),
                    "b" to JsonValue.StringValue("3"),
                ),
            )

        // The first b stays first, and its value is the later write.
        assertEquals(
            listOf(
                "b" to JsonValue.StringValue("3"),
                "a" to JsonValue.StringValue("2"),
            ),
            objectValue.members,
        )
        assertEquals(JsonValue.StringValue("3"), objectValue["b"])
        assertNull(objectValue["missing"])
    }

    /**
     * Copies object members so later writes to the source list are invisible.
     */
    @Test
    fun copiesObjectMembersAtConstruction() {
        val source =
            mutableListOf(
                "a" to JsonValue.BooleanValue(false),
            )
        val objectValue = JsonValue.ObjectValue.of(source)

        // A write after construction belongs to the caller, not the snapshot.
        source.add("b" to JsonValue.BooleanValue(true))
        assertEquals(listOf("a" to JsonValue.BooleanValue(false)), objectValue.members)
    }

    /**
     * Treats object order as part of equality.
     */
    @Test
    fun distinguishesObjectMemberOrder() {
        val forward =
            JsonValue.ObjectValue.of(
                listOf(
                    "a" to JsonValue.NumberValue.of(1),
                    "b" to JsonValue.NumberValue.of(2),
                ),
            )
        val reverse =
            JsonValue.ObjectValue.of(
                listOf(
                    "b" to JsonValue.NumberValue.of(2),
                    "a" to JsonValue.NumberValue.of(1),
                ),
            )

        // Same names and values in another order are a different snapshot.
        assertNotEquals(forward, reverse)
        assertEquals(forward, JsonValue.ObjectValue.of(forward.members))
    }
}

/**
 * Adds [value] through the Java list implementation.
 *
 * [java.util.List.copyOf] returns a platform list that rejects writes. The
 * helper keeps that check out of the Kotlin collection cast warned by the compiler.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addToPlatformList(
    values: List<JsonValue>,
    value: JsonValue,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = values as java.util.List<JsonValue>
    platformList.add(value)
}

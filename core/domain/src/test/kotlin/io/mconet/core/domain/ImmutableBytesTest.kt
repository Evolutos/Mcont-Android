// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame

/**
 * Behavioral checks for [ImmutableBytes] copies and content equality.
 */
class ImmutableBytesTest {
    /**
     * Copies on construction and again when the bytes are read back.
     */
    @Test
    fun copiesOnConstructionAndOnRead() {
        val source = byteArrayOf(1, 2, 3)
        val snapshot = ImmutableBytes.copyOf(source)

        // A later write to the source must not change the snapshot.
        source[0] = 9
        val read = snapshot.toByteArray()
        assertContentEquals(byteArrayOf(1, 2, 3), read)

        // A write to the returned array must not change the next read.
        read[0] = 8
        assertContentEquals(byteArrayOf(1, 2, 3), snapshot.toByteArray())
        assertNotSame(read, snapshot.toByteArray())
    }

    /**
     * Treats equal contents as equal and different contents as different.
     */
    @Test
    fun comparesContents() {
        val first = ImmutableBytes.copyOf(byteArrayOf(1, 2))
        val second = ImmutableBytes.copyOf(byteArrayOf(1, 2))
        val different = ImmutableBytes.copyOf(byteArrayOf(1, 3))

        // Distinct copies of the same bytes are equal. The empty snapshot matches
        // a freshly copied empty array.
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertNotEquals(first, different)
        assertEquals(ImmutableBytes.EMPTY, ImmutableBytes.copyOf(byteArrayOf()))
        assertEquals("ImmutableBytes(size=2)", first.toString())
    }

    /**
     * Copies only the requested half-open range.
     */
    @Test
    fun copiesABoundedRange() {
        val source = byteArrayOf(1, 2, 3, 4)
        val snapshot = ImmutableBytes.copyOf(source, 1, 3)

        // The window is [1, 3), so the first and last source bytes are excluded.
        assertContentEquals(byteArrayOf(2, 3), snapshot.toByteArray())
        assertEquals(0, ImmutableBytes.copyOf(source, 2, 2).size)
        assertFailsWith<IllegalArgumentException> {
            ImmutableBytes.copyOf(source, 2, 1)
        }
        assertFailsWith<IllegalArgumentException> {
            ImmutableBytes.copyOf(source, -1, 1)
        }
        assertFailsWith<IllegalArgumentException> {
            ImmutableBytes.copyOf(source, 0, source.size + 1)
        }
    }
}

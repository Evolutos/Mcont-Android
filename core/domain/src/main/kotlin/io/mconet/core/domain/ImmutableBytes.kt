// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Byte sequence that cannot be changed through another holder's array.
 *
 * Construction copies the caller's bytes. Every method that returns a [ByteArray]
 * copies them again, so a caller cannot reach the stored array. Equality and
 * hashing use the byte contents, not object identity.
 */
class ImmutableBytes private constructor(
    private val bytes: ByteArray,
) {
    /**
     * Number of stored bytes.
     *
     * The size is the snapshot length. It does not allocate another copy.
     */
    val size: Int
        get() {
            // Reading the length does not expose the stored array.
            return bytes.size
        }

    /**
     * Returns a new array containing the stored bytes.
     *
     * Mutating the returned array does not change this value.
     */
    fun toByteArray(): ByteArray {
        // Copy at the read boundary. Returning the field would let the caller
        // modify the value that other holders still observe.
        return bytes.copyOf()
    }

    /**
     * Compares two values by their bytes.
     *
     * Two instances with the same contents are equal even when they were copied
     * from different arrays.
     */
    override fun equals(other: Any?): Boolean {
        // Identity is not the contract. Different instances can carry the same bytes.
        if (other !is ImmutableBytes) {
            return false
        }
        return bytes.contentEquals(other.bytes)
    }

    /**
     * Hashes the stored bytes.
     */
    override fun hashCode(): Int {
        // Content hash matches content equality.
        return bytes.contentHashCode()
    }

    /**
     * Returns a description of the length without the stored bytes.
     *
     * The bytes may be a payload or other bulk data, so the description does not
     * print them.
     */
    override fun toString(): String {
        // Size is enough to tell values apart in a log without copying the payload
        // into the message.
        return "ImmutableBytes(size=$size)"
    }

    /**
     * Copies caller arrays into [ImmutableBytes] values.
     */
    companion object {
        /**
         * Empty byte snapshot.
         *
         * The constant is a real empty copy, not a shared mutable array.
         */
        val EMPTY: ImmutableBytes = ImmutableBytes(byteArrayOf())

        /**
         * Returns a snapshot of every byte in [source].
         *
         * Later writes to [source] do not change the returned value.
         */
        fun copyOf(source: ByteArray): ImmutableBytes {
            // copyOf allocates the snapshot that the private constructor stores.
            return ImmutableBytes(source.copyOf())
        }

        /**
         * Returns a snapshot of [source] from [fromIndex] inclusive to [toIndex] exclusive.
         *
         * @throws IllegalArgumentException when the range is outside [source].
         */
        fun copyOf(
            source: ByteArray,
            fromIndex: Int,
            toIndex: Int,
        ): ImmutableBytes {
            // Reject a reversed or out-of-range window before allocating.
            require(fromIndex >= 0 && toIndex <= source.size && fromIndex <= toIndex) {
                "The byte range is outside the source array."
            }
            // copyOfRange copies only the requested window into the snapshot.
            return ImmutableBytes(source.copyOfRange(fromIndex, toIndex))
        }
    }
}

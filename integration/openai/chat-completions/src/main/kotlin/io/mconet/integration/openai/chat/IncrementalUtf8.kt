// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Decodes UTF-8 incrementally and reports malformed bytes.
 *
 * A character split across calls is completed when its remaining bytes arrive.
 * The final call must set [decode]'s end flag so a trailing partial character
 * is rejected instead of being dropped.
 */
internal class IncrementalUtf8 {
    private val decoder =
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    private var pending: ByteArray = byteArrayOf()

    /**
     * Returns the characters completed by [bytes].
     *
     * Bytes that do not yet form a character stay pending for the next call.
     * [endOfInput] is true only after the last frame. A malformed sequence
     * raises [CharacterCodingException].
     */
    fun decode(
        bytes: ByteArray,
        endOfInput: Boolean,
    ): String {
        val combined = ByteArray(pending.size + bytes.size)
        pending.copyInto(combined)
        bytes.copyInto(combined, pending.size)
        val input = ByteBuffer.wrap(combined)
        var output = CharBuffer.allocate(outputCapacity(combined.size))
        output = drain(input, output, endOfInput)
        pending = ByteArray(input.remaining())
        input.get(pending)
        if (endOfInput) {
            output = flush(output)
        }
        output.flip()
        return output.toString()
    }

    /**
     * Decodes [input] into [buffer], growing the buffer when the decoder fills it.
     */
    private fun drain(
        input: ByteBuffer,
        buffer: CharBuffer,
        endOfInput: Boolean,
    ): CharBuffer {
        var output = buffer
        var pending = true
        while (pending) {
            val result = decoder.decode(input, output, endOfInput)
            if (result.isOverflow) {
                output = grow(output)
            } else {
                if (result.isError) {
                    result.throwException()
                }
                pending = false
            }
        }
        return output
    }

    /**
     * Writes a trailing character the decoder has been holding.
     */
    private fun flush(buffer: CharBuffer): CharBuffer {
        var output = buffer
        var pending = true
        while (pending) {
            val result = decoder.flush(output)
            if (result.isOverflow) {
                output = grow(output)
            } else {
                if (result.isError) {
                    result.throwException()
                }
                pending = false
            }
        }
        return output
    }

    /**
     * Returns a larger buffer that already contains [output]'s decoded characters.
     */
    private fun grow(output: CharBuffer): CharBuffer {
        val bigger = CharBuffer.allocate(output.capacity() * 2)
        output.flip()
        bigger.put(output)
        return bigger
    }

    /**
     * Returns a buffer large enough for [byteCount] UTF-8 bytes.
     *
     * One byte can become one character, and a final partial sequence may add
     * another character when the stream ends.
     */
    private fun outputCapacity(byteCount: Int): Int = maxOf(byteCount, 1) * 2 + 8
}

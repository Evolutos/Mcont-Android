// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a stream reader consumes frames without a client engine.
 */
class ServerStreamReaderTest {
    /**
     * Reports each frame as text and returns their concatenation.
     */
    @Test
    fun reportsTextAndReturnsTheAggregate() {
        val reader = ConcatenatingReader()
        val pieces = mutableListOf<String>()
        val value =
            runBlocking {
                reader.read(
                    frames = flowOf(frame("ab"), frame("c")),
                    maxBodyBytes = 16L,
                    maxFrameBytes = 8L,
                    onText = { piece -> pieces.add(piece) },
                )
            }

        // Each piece is reported, and the aggregate is an erased value.
        assertEquals(listOf("ab", "c"), pieces)
        assertEquals("json.value", value.typeId.value)
        assertEquals("abc", value.value)
    }
}

/**
 * Reader that treats each frame as ISO-8859-1 text.
 */
private class ConcatenatingReader : ServerStreamReader {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "stream.reader",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue {
        // The ceilings are part of the read. Each frame is reported before the aggregate is returned.
        require(maxBodyBytes > 0L && maxFrameBytes > 0L)
        val text = StringBuilder()
        frames.collect { frame ->
            val piece = String(frame.toByteArray(), Charsets.ISO_8859_1)
            onText(piece)
            text.append(piece)
        }
        return ErasedRuntimeValue(OpenIdentifier.of("json.value"), text.toString())
    }
}

/**
 * Returns one frame containing [text].
 */
private fun frame(text: String): ImmutableBytes {
    // The bytes are the text. They are not a client-engine buffer.
    return ImmutableBytes.copyOf(text.encodeToByteArray())
}

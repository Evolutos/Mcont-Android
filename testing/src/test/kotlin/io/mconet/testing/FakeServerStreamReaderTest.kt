// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that a fake reader returns the type id it was given.
 */
class FakeServerStreamReaderTest {
    /**
     * Returns the supplied type id and leaves the frames unread.
     */
    @Test
    fun returnsTheCallerTypeId() {
        val typeId = OpenIdentifier.of("protocol.openai.chat-response")
        val reader = FakeServerStreamReader(typeId, value = null)
        val frames = flowOf(ImmutableBytes.copyOf(byteArrayOf(1)))
        val payload =
            runBlocking {
                reader.read(frames, maxBodyBytes = 10L, maxFrameBytes = 4L) { text ->
                    // A callback would mean the fake interpreted a frame.
                    error(text)
                }
            }

        // The type id is unchanged. The stored value stays null.
        assertEquals(typeId, payload.typeId)
        assertNull(payload.value)
        assertNull(payload.schemaId)
    }
}

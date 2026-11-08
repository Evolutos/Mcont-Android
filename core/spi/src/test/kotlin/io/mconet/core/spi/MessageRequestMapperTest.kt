// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TextMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Checks that a message mapper returns an unencoded value for the message list.
 */
class MessageRequestMapperTest {
    /**
     * Returns the messages themselves as the erased payload.
     */
    @Test
    fun returnsTheMessagesWithoutEncodingThem() {
        val messages = listOf(TextMessage(OpenIdentifier.of("message.user"), " hello "))
        val mapper =
            MessageRequestMapper { received ->
                // The payload is the list. It is not turned into bytes or a provider document.
                ErasedRuntimeValue(OpenIdentifier.of("protocol.messages"), received)
            }
        val mapped = mapper.mapMessages(messages)

        // The text stays on the original message, and the type id is separate from that text.
        assertEquals("protocol.messages", mapped.typeId.value)
        assertSame(messages, mapped.value)
    }
}

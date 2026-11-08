// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ToolCall
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Checks that a convenience turn keeps its text and optional facts.
 */
class ConversationMessageTest {
    /**
     * Stores a user turn and detaches the image list.
     */
    @Test
    fun storesTextAndDetachesImages() {
        val image = ConversationImage(mediaType = "image/png", bytes = ImmutableBytes.copyOf(byteArrayOf(1)))
        val images = mutableListOf(image)
        val message = ConversationMessage(role = "user", text = "  hi  ", images = images)
        images.clear()

        // Clearing the caller list does not remove the stored image. The text is not trimmed.
        assertEquals("user", message.role)
        assertEquals("  hi  ", message.text)
        assertEquals(listOf(image), message.images)
        assertNull(message.toolCallId)
        assertTrue(message.toolCalls.isEmpty())
    }

    /**
     * Stores a tool result id and an assistant call list.
     */
    @Test
    fun storesToolFacts() {
        val call =
            ToolCall(
                id = OpenIdentifier.of("call.1"),
                name = OpenIdentifier.of("tool.lookup"),
                arguments = "{ }",
            )
        val calls = mutableListOf(call)
        val message =
            ConversationMessage(
                role = "assistant",
                text = "",
                toolCallId = " call ",
                toolCalls = calls,
            )
        calls.clear()

        // The empty text and the spaced id stay. The call list is a snapshot.
        assertEquals("", message.text)
        assertEquals(" call ", message.toolCallId)
        assertEquals(listOf(call), message.toolCalls)
        assertEquals(message, ConversationMessage(role = "assistant", text = "", toolCallId = " call ", toolCalls = listOf(call)))
    }

    /**
     * Rejects a role outside the four conversation names.
     */
    @Test
    fun rejectsAnUnknownRole() {
        val thrown =
            assertFailsWith<IllegalArgumentException> {
                ConversationMessage(role = "message.user", text = "hi")
            }

        // The standard role id is not accepted in place of the short name.
        assertEquals("The message role must be system, user, assistant, or tool.", thrown.message)
    }
}

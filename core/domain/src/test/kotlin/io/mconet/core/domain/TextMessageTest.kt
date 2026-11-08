// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks exact text and the optional tool and artifact facts on a turn.
 */
class TextMessageTest {
    /**
     * Keeps an empty string and does not invent tool or artifact facts.
     */
    @Test
    fun keepsEmptyTextWithoutOptionalFacts() {
        val message = TextMessage(role = OpenIdentifier.of("message.user"), text = "")

        // Empty text is a turn. Omitted references stay null and no calls are added.
        assertEquals("", message.text)
        assertNull(message.artifactId)
        assertNull(message.toolCallId)
        assertEquals(emptyList(), message.toolCalls)
    }

    /**
     * Preserves spaces, an artifact reference, a tool result id, and call order.
     */
    @Test
    fun keepsExactTextAndTheSuppliedToolFacts() {
        val calls =
            mutableListOf(
                ToolCall(OpenIdentifier.of("call.one"), OpenIdentifier.of("lookup"), "{"),
                ToolCall(OpenIdentifier.of("call.two"), OpenIdentifier.of("lookup"), " "),
            )
        val message =
            TextMessage(
                role = OpenIdentifier.of("message.assistant"),
                text = " 你好 ",
                artifactId = OpenIdentifier.of("artifact.photo"),
                toolCallId = OpenIdentifier.of("call.previous"),
                toolCalls = calls,
            )
        calls.clear()

        // Spaces and the incomplete argument text stay, and the input list can no longer change the turn.
        assertEquals(" 你好 ", message.text)
        assertEquals(OpenIdentifier.of("artifact.photo"), message.artifactId)
        assertEquals(OpenIdentifier.of("call.previous"), message.toolCallId)
        assertEquals(listOf("call.one", "call.two"), message.toolCalls.map { call -> call.id.value })
        assertEquals(listOf("{", " "), message.toolCalls.map { call -> call.arguments })
        assertFailsWith<UnsupportedOperationException> {
            addCall(
                message.toolCalls,
                ToolCall(OpenIdentifier.of("call.three"), OpenIdentifier.of("lookup"), ""),
            )
        }
    }
}

/**
 * Adds [call] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addCall(
    calls: List<ToolCall>,
    call: ToolCall,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = calls as java.util.List<ToolCall>
    platformList.add(call)
}

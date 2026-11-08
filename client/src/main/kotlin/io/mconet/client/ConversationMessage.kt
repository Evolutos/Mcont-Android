// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ToolCall

/**
 * One text turn in a convenience conversation.
 *
 * [role] is `system`, `user`, `assistant`, or `tool`. [text] is kept exactly,
 * including the empty string and surrounding spaces. [images] and [toolCalls]
 * are ordered snapshots; an empty list means that fact was not supplied.
 * [toolCallId] is absent when null and is not parsed. This turn does not build
 * a task message or execute a tool.
 */
class ConversationMessage private constructor(
    val role: String,
    val text: String,
    val images: List<ConversationImage>,
    val toolCallId: String?,
    val toolCalls: List<ToolCall>,
) {
    /**
     * Compares the role, text, images, tool call id, and tool calls.
     */
    override fun equals(other: Any?): Boolean {
        // Text and the tool-call id compare exactly, including spaces.
        if (other !is ConversationMessage) {
            return false
        }
        return role == other.role &&
            text == other.text &&
            images == other.images &&
            toolCallId == other.toolCallId &&
            toolCalls == other.toolCalls
    }

    /**
     * Hashes the role, text, images, tool call id, and tool calls.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(role, text, images, toolCallId, toolCalls)
    }

    /**
     * Returns the role, text, and the optional tool facts.
     */
    override fun toString(): String {
        // The description is this turn. It does not parse tool arguments.
        return "ConversationMessage(role=$role, text=$text, images=$images, " +
            "toolCallId=$toolCallId, toolCalls=$toolCalls)"
    }

    /**
     * Builds one convenience turn.
     */
    companion object {
        /**
         * Returns a turn that snapshots [images] and [toolCalls].
         *
         * [role] must be one of the four conversation roles. [text] and
         * [toolCallId] are not trimmed. A null [toolCallId] means this turn
         * did not name a call.
         *
         * @throws IllegalArgumentException when [role] is not a conversation role.
         */
        operator fun invoke(
            role: String,
            text: String,
            images: List<ConversationImage> = emptyList(),
            toolCallId: String? = null,
            toolCalls: List<ToolCall> = emptyList(),
        ): ConversationMessage {
            // The four names are the whole role vocabulary. Other text is not stored.
            require(role in ROLES) {
                "The message role must be system, user, assistant, or tool."
            }
            return ConversationMessage(
                role,
                text,
                java.util.List.copyOf(images),
                toolCallId,
                java.util.List.copyOf(toolCalls),
            )
        }
    }
}

/** Roles a convenience turn can name. */
private val ROLES: Set<String> = setOf("system", "user", "assistant", "tool")

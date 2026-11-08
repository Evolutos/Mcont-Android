// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One assistant choice that asked the application to run functions.
 *
 * [text] is that choice's text, kept exactly. [toolCalls] is the ordered
 * snapshot of calls on that choice. A turn always contains at least one call.
 * This value does not run a function or decide whether the names are registered.
 */
class AssistantToolTurn private constructor(
    val text: String,
    val toolCalls: List<ToolCall>,
) {
    /**
     * Compares the text and the tool calls.
     */
    override fun equals(other: Any?): Boolean {
        // Call order is part of the choice. A different order is a different turn.
        if (other !is AssistantToolTurn) {
            return false
        }
        return text == other.text && toolCalls == other.toolCalls
    }

    /**
     * Hashes the text and the tool calls.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(text, toolCalls)
    }

    /**
     * Returns the text and the tool calls.
     */
    override fun toString(): String {
        // The description is the stored choice, not a provider payload.
        return "AssistantToolTurn(text=$text, toolCalls=$toolCalls)"
    }

    /**
     * Builds one assistant choice that requested tools.
     */
    companion object {
        /**
         * Returns a turn that snapshots [toolCalls].
         *
         * [text] is not trimmed. [toolCalls] must contain at least one call.
         *
         * @throws IllegalArgumentException when [toolCalls] is empty.
         */
        operator fun invoke(
            text: String,
            toolCalls: List<ToolCall>,
        ): AssistantToolTurn {
            // An empty list is not a request. The caller keeps that choice out of this list.
            require(toolCalls.isNotEmpty()) {
                "An assistant tool turn needs at least one tool call."
            }
            return AssistantToolTurn(text, java.util.List.copyOf(toolCalls))
        }
    }
}

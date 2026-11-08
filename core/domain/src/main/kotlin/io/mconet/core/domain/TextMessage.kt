// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One participant turn made of text and optional tool or artifact facts.
 *
 * [text] keeps the supplied Unicode, including the empty string and surrounding
 * spaces. [artifactId] and [toolCallId] are absent when null. [toolCalls] is an
 * ordered snapshot; an empty list means this turn requested no tools. The
 * argument text inside each call stays unparsed.
 */
class TextMessage private constructor(
    val role: OpenIdentifier,
    val text: String,
    val artifactId: OpenIdentifier?,
    val toolCallId: OpenIdentifier?,
    val toolCalls: List<ToolCall>,
) {
    /**
     * Compares the role, text, optional references, and call snapshot.
     */
    override fun equals(other: Any?): Boolean {
        // Text is compared exactly, so a difference in spaces is a different turn.
        if (other !is TextMessage) {
            return false
        }
        return role == other.role &&
            text == other.text &&
            artifactId == other.artifactId &&
            toolCallId == other.toolCallId &&
            toolCalls == other.toolCalls
    }

    /**
     * Hashes the role, text, optional references, and call snapshot.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality, including an empty call list.
        return java.util.Objects.hash(role, text, artifactId, toolCallId, toolCalls)
    }

    /**
     * Returns the role, text, optional references, and call snapshot.
     */
    override fun toString(): String {
        // The description is this turn. It does not parse tool arguments.
        return "TextMessage(role=$role, text=$text, artifactId=$artifactId, " +
            "toolCallId=$toolCallId, toolCalls=$toolCalls)"
    }

    /**
     * Builds one text turn.
     */
    companion object {
        /**
         * Returns a turn that snapshots [toolCalls] and keeps [text] unchanged.
         *
         * A null [artifactId] or [toolCallId] means that reference was omitted.
         * An empty [toolCalls] list means no calls were requested. The text is
         * not trimmed, and the empty string is legal.
         */
        operator fun invoke(
            role: OpenIdentifier,
            text: String,
            artifactId: OpenIdentifier? = null,
            toolCallId: OpenIdentifier? = null,
            toolCalls: List<ToolCall> = emptyList(),
        ): TextMessage {
            // copyOf detaches the call list from a list the caller can still modify.
            return TextMessage(
                role,
                text,
                artifactId,
                toolCallId,
                java.util.List.copyOf(toolCalls),
            )
        }
    }
}

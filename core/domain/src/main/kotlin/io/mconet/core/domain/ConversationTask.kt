// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Conversation work requested from a model.
 *
 * [descriptor] identifies the task family. [messages], [artifacts], and [tools]
 * are ordered snapshots. [parameters] is absent when null. Construction stores
 * these values and does not check duplicate tool names or generation ranges.
 */
class ConversationTask private constructor(
    val descriptor: TaskDescriptor,
    val messages: List<TextMessage>,
    val artifacts: List<ImageArtifact>,
    val tools: List<ToolDeclaration>,
    val parameters: GenerationParameters?,
) {
    /**
     * Compares the descriptor, snapshots, and generation controls.
     */
    override fun equals(other: Any?): Boolean {
        // Order in each snapshot is part of the task.
        if (other !is ConversationTask) {
            return false
        }
        return descriptor == other.descriptor &&
            messages == other.messages &&
            artifacts == other.artifacts &&
            tools == other.tools &&
            parameters == other.parameters
    }

    /**
     * Hashes the descriptor, snapshots, and generation controls.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(descriptor, messages, artifacts, tools, parameters)
    }

    /**
     * Returns the descriptor, snapshots, and generation controls.
     */
    override fun toString(): String {
        // The description is the stored task. It does not validate the controls.
        return "ConversationTask(descriptor=$descriptor, messages=$messages, artifacts=$artifacts, " +
            "tools=$tools, parameters=$parameters)"
    }

    /**
     * Builds one conversation task.
     */
    companion object {
        /**
         * Returns a task that snapshots [messages], [artifacts], and [tools].
         *
         * Empty lists stay empty. A null [parameters] means generation controls
         * were omitted. The lists are copied, so later edits by the caller do
         * not change the task.
         */
        operator fun invoke(
            descriptor: TaskDescriptor,
            messages: List<TextMessage> = emptyList(),
            artifacts: List<ImageArtifact> = emptyList(),
            tools: List<ToolDeclaration> = emptyList(),
            parameters: GenerationParameters? = null,
        ): ConversationTask {
            // copyOf detaches each snapshot from a list the caller can still modify.
            return ConversationTask(
                descriptor,
                java.util.List.copyOf(messages),
                java.util.List.copyOf(artifacts),
                java.util.List.copyOf(tools),
                parameters,
            )
        }
    }
}

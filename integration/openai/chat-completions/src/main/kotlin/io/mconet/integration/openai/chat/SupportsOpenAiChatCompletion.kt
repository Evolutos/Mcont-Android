// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TaskDescriptor

/**
 * Returns whether this chat integration can handle [target], [task], and [mode].
 *
 * The protocol must be `openai.chat.completions` and the task must be
 * `conversation.generate`. [mode] must be unary or a server stream. Comparison
 * is exact. The model name is not read, and no request is planned or sent.
 */
fun supportsOpenAiChatCompletion(
    target: ModelTarget,
    task: TaskDescriptor,
    mode: InteractionMode,
): Boolean {
    val protocolMatches = target.protocolId == OpenIdentifier.of(CHAT_COMPLETIONS_PROTOCOL)
    val taskMatches = task.type == OpenIdentifier.of(CONVERSATION_GENERATE_TASK)
    if (!protocolMatches || !taskMatches) {
        return false
    }
    // Only the two text modes are accepted. Another mode stays distinct.
    return mode == InteractionMode.unary || mode == InteractionMode.serverStream
}

/** Protocol id this integration handles. */
private const val CHAT_COMPLETIONS_PROTOCOL: String = "openai.chat.completions"

/** Task type this integration handles. */
private const val CONVERSATION_GENERATE_TASK: String = "conversation.generate"

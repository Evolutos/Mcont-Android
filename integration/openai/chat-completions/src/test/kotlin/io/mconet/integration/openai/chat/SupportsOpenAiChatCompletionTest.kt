// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TaskDescriptor
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SupportsOpenAiChatCompletionTest {
    @Test
    fun acceptsOnlyChatCompletionsConversationModes() {
        val target = chatTarget(modelName = "gpt-a")
        val otherModel = chatTarget(modelName = "gpt-b")
        val task = TaskDescriptor(type = OpenIdentifier.of("conversation.generate"))
        assertTrue(supportsOpenAiChatCompletion(target, task, InteractionMode.unary))
        assertTrue(supportsOpenAiChatCompletion(otherModel, task, InteractionMode.serverStream))
        assertFalse(
            supportsOpenAiChatCompletion(
                target.copy(protocolId = OpenIdentifier.of("other.protocol")),
                task,
                InteractionMode.unary,
            ),
        )
        assertFalse(
            supportsOpenAiChatCompletion(
                target,
                TaskDescriptor(type = OpenIdentifier.of("conversation.other")),
                InteractionMode.unary,
            ),
        )
        val extension = checkNotNull(InteractionMode.parse("extension.mode"))
        assertFalse(supportsOpenAiChatCompletion(target, task, extension))
    }
}

private fun chatTarget(modelName: String): ModelTarget =
    ModelTarget(
        serviceId = OpenIdentifier.of("service.example"),
        protocolId = OpenIdentifier.of("openai.chat.completions"),
        modelName = modelName,
    )

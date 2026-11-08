// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks the stored parts of a conversation task.
 */
class ConversationTaskTest {
    /**
     * Allows a task whose lists and generation controls are absent.
     */
    @Test
    fun allowsEmptySnapshotsAndOmittedParameters() {
        val task = ConversationTask(TaskDescriptor(OpenIdentifier.of("conversation.generate")))

        // Empty lists are present snapshots. Omitted controls stay null.
        assertEquals("conversation.generate", task.descriptor.type.value)
        assertEquals(emptyList(), task.messages)
        assertEquals(emptyList(), task.artifacts)
        assertEquals(emptyList(), task.tools)
        assertNull(task.parameters)
    }

    /**
     * Keeps message, artifact, and tool order, and detaches those lists.
     */
    @Test
    fun keepsTheSuppliedSnapshots() {
        val messages =
            mutableListOf(
                TextMessage(OpenIdentifier.of("message.user"), " hello "),
            )
        val artifacts =
            mutableListOf(
                ImageArtifact.Uri(
                    OpenIdentifier.of("artifact.photo"),
                    UriValue.absolute("https://cdn.example/a.png"),
                ),
            )
        val tools =
            mutableListOf(
                ToolDeclaration(
                    OpenIdentifier.of("lookup.weather"),
                    JsonValue.ObjectValue.of(emptyList()),
                ),
            )
        val parameters = GenerationParameters(temperature = -0.0)
        val task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                messages = messages,
                artifacts = artifacts,
                tools = tools,
                parameters = parameters,
            )
        messages.clear()

        // The task keeps the original text, URI, tool name, and negative zero.
        assertEquals(" hello ", task.messages.single().text)
        assertEquals("https://cdn.example/a.png", (task.artifacts.single() as ImageArtifact.Uri).uri.value)
        assertEquals(OpenIdentifier.of("lookup.weather"), task.tools.single().name)
        assertEquals(parameters, task.parameters)
        assertFailsWith<UnsupportedOperationException> {
            addMessage(task.messages, TextMessage(OpenIdentifier.of("message.user"), "later"))
        }
    }
}

/**
 * Adds [message] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addMessage(
    messages: List<TextMessage>,
    message: TextMessage,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = messages as java.util.List<TextMessage>
    platformList.add(message)
}

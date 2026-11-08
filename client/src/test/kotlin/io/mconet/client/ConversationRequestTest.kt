// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.authorization.standard.NoAuthorization
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.ToolCall
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks that a convenience input becomes a model request without a runtime call.
 */
class ConversationRequestTest {
    /**
     * Keeps the target, access, text, and role, and declares no tools.
     */
    @Test
    fun buildsAConversationTaskFromText() {
        val target = target()
        val access = ServiceAccess(UriValue.parse("https://api.example/v1"), NoAuthorization)
        val input =
            ConversationRequestInput(
                target = target,
                messages = listOf(ConversationMessage(role = "user", text = "  hi  ")),
                serviceAccess = access,
            )
        val request = conversationRequest(input)
        val task = request.task

        // The envelope uses the caller's target and access. The task family is conversation.
        assertSame(target, request.target)
        assertSame(access, request.serviceAccess)
        val message = task.messages.single()
        assertEquals("conversation.generate", task.descriptor.type.value)
        assertEquals("message.user", message.role.value)
        assertEquals("  hi  ", message.text)
        assertTrue(task.artifacts.isEmpty())
        assertTrue(task.tools.isEmpty())
        assertNull(task.parameters)
    }

    /**
     * Treats a missing tool list and an empty tool list the same.
     */
    @Test
    fun omitsToolsWhenTheListIsMissingOrEmpty() {
        val missing = conversationRequest(input(tools = null))
        val empty = conversationRequest(input(tools = emptyList()))

        // Neither list adds a declaration. The messages stay in order.
        assertTrue(missing.task.tools.isEmpty())
        assertTrue(empty.task.tools.isEmpty())
        assertEquals(listOf("message.system", "message.assistant"), missing.task.messages.map { message -> message.role.value })
    }

    /**
     * Copies a declaration and one image reference.
     */
    @Test
    fun storesOneToolAndOneImage() {
        val bytes = ImmutableBytes.copyOf(byteArrayOf(1, 2))
        val schema = JsonValue.ObjectValue.of(listOf("type" to JsonValue.StringValue("object")))
        val call =
            ToolCall(
                id = OpenIdentifier.of("call.1"),
                name = OpenIdentifier.of("tool.lookup"),
                arguments = "{ }",
            )
        val input =
            input(
                messages =
                    listOf(
                        ConversationMessage(
                            role = "assistant",
                            text = "",
                            images =
                                listOf(
                                    ConversationImage(mediaType = "image/png", bytes = bytes),
                                ),
                            toolCalls = listOf(call),
                        ),
                    ),
                tools =
                    listOf(
                        ConversationTool(
                            name = OpenIdentifier.of("tool.lookup"),
                            parameters = schema,
                            description = "  ",
                        ),
                    ),
            )
        val task = conversationRequest(input).task
        val artifact = assertIs<ImageArtifact.Inline>(task.artifacts.single())

        // The image id is referenced by the same turn. The tool has no implementation.
        val message = task.messages.single()
        val tool = task.tools.single()
        assertEquals("image-0-0", artifact.id.value)
        assertEquals(bytes, artifact.bytes)
        assertEquals("image/png", artifact.mediaType)
        assertEquals(artifact.id, message.artifactId)
        assertEquals(listOf(call), message.toolCalls)
        assertEquals("tool.lookup", tool.name.value)
        assertEquals(schema, tool.parameters)
        assertEquals("  ", tool.description)
    }

    /**
     * Stores a readable URI and a tool call id.
     */
    @Test
    fun storesAUriImageAndAToolCallId() {
        val input =
            input(
                messages =
                    listOf(
                        ConversationMessage(
                            role = "tool",
                            text = "done",
                            images = listOf(ConversationImage(uri = "https://images.example/a.png")),
                            toolCallId = "call.1",
                        ),
                    ),
            )
        val task = conversationRequest(input).task
        val message = task.messages.single()
        val artifact = assertIs<ImageArtifact.Uri>(task.artifacts.single())

        // The URI text is unchanged. The call id is an open identifier.
        assertEquals("https://images.example/a.png", artifact.uri.value)
        assertEquals("call.1", message.toolCallId?.value)
        assertEquals("message.tool", message.role.value)
    }

    /**
     * Rejects two images on one message.
     */
    @Test
    fun rejectsASecondImage() {
        val bytes = ImmutableBytes.copyOf(byteArrayOf(1))
        val thrown =
            assertFailsWith<IllegalArgumentException> {
                conversationRequest(
                    input(
                        messages =
                            listOf(
                                ConversationMessage(
                                    role = "user",
                                    text = "hi",
                                    images =
                                        listOf(
                                            ConversationImage(mediaType = "image/png", bytes = bytes),
                                            ConversationImage(uri = "https://images.example/a.png"),
                                        ),
                                ),
                            ),
                    ),
                )
            }

        // The second image is not dropped from the catalog.
        assertEquals("A conversation message can reference one image.", thrown.message)
    }

    /**
     * Rejects a non-image media type and a URI that carries userinfo.
     */
    @Test
    fun rejectsAnUnreadableImage() {
        val bytes = ImmutableBytes.copyOf(byteArrayOf(1))
        val plainType =
            assertFailsWith<IllegalArgumentException> {
                conversationRequest(input(messages = listOf(imageMessage(ConversationImage(mediaType = "text/plain", bytes = bytes)))))
            }
        val userinfo =
            assertFailsWith<IllegalArgumentException> {
                val secretUri = "https://user:secret@images.example/a.png"
                conversationRequest(input(messages = listOf(imageMessage(ConversationImage(uri = secretUri)))))
            }

        // The failure does not repeat the userinfo.
        assertEquals("An inline image requires an image media type.", plainType.message)
        assertEquals(
            "An image source must be inline bytes or an absolute http(s) or data image URI.",
            userinfo.message,
        )
        assertEquals(false, userinfo.message!!.contains("secret"))
    }

    /**
     * Rejects a tool call id that is not an open identifier.
     */
    @Test
    fun rejectsAnIllegalToolCallId() {
        val thrown =
            assertFailsWith<IllegalArgumentException> {
                conversationRequest(
                    input(
                        messages =
                            listOf(
                                ConversationMessage(role = "tool", text = "done", toolCallId = "not an id"),
                            ),
                    ),
                )
            }

        // The rejected text is not copied into the message.
        assertEquals("The tool call id is not an open identifier.", thrown.message)
    }

    /**
     * Returns a user turn that carries [image].
     */
    private fun imageMessage(image: ConversationImage): ConversationMessage {
        // The text is fixed so the failure is about the image.
        return ConversationMessage(role = "user", text = "hi", images = listOf(image))
    }

    /**
     * Returns an input whose messages default to a system turn and an assistant turn.
     */
    private fun input(
        messages: List<ConversationMessage> =
            listOf(
                ConversationMessage(role = "system", text = "rules"),
                ConversationMessage(role = "assistant", text = "ok"),
            ),
        tools: List<ConversationTool>? = null,
    ): ConversationRequestInput {
        // The target stays fixed so the tests can compare the task.
        return ConversationRequestInput(target(), messages, tools)
    }

    /**
     * Returns the target used by these tests.
     */
    private fun target(): ModelTarget {
        // The protocol is stored as supplied.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }
}

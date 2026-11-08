// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.authorization.standard.NoAuthorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.integration.openai.chat.OpenAiChatCompletionAdapter
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks the chat factory defaults, the binding resolver, and close.
 */
class OpenAiCompatibleClientTest {
    /**
     * Rejects a configuration that also supplies a target or service access.
     */
    @Test
    fun rejectsASecondTargetOrServiceAccess() {
        val target = chatTarget("caller-model")
        val access = ServiceAccess(UriValue.parse("https://api.example/v1"), NoAuthorization)
        val secretTarget = chatTarget("secret-model")
        val secretAccess = ServiceAccess(UriValue.parse("https://secret.example/v1"), NoAuthorization)
        val targetFailure =
            assertFailsWith<IllegalArgumentException> {
                openAiCompatibleClient(target, access, ModelClientConfiguration(defaultTarget = secretTarget))
            }
        val accessFailure =
            assertFailsWith<IllegalArgumentException> {
                openAiCompatibleClient(target, access, ModelClientConfiguration(defaultServiceAccess = secretAccess))
            }

        // The argument error is raised before a client exists. The conflicting values are not copied out.
        assertEquals("The factory argument already sets the client target.", targetFailure.message)
        assertEquals("The factory argument already sets the client service access.", accessFailure.message)
        assertTrue(!targetFailure.message!!.contains("secret-model"))
        assertTrue(!accessFailure.message!!.contains("secret.example"))
    }

    /**
     * Installs the chat adapter and reader, then rejects calls after close.
     */
    @Test
    fun installsChatDefaultsAndRejectsCallsAfterClose() {
        val client =
            openAiCompatibleClient(
                chatTarget("caller-model"),
                ServiceAccess(UriValue.parse("https://api.example/v1"), NoAuthorization),
            )
        try {
            val interact =
                assertFailsWith<ModelInteractionException> {
                    runBlocking { client.interact(foreignRequest()) }
                }
            val streamed = client.stream(foreignRequest())
            val output =
                assertFailsWith<ModelInteractionException> {
                    runBlocking { streamed.output() }
                }
            runBlocking { client.close() }
            val closed =
                assertFailsWith<ModelInteractionException> {
                    runBlocking { client.interact(foreignRequest()) }
                }

            // A foreign protocol reaches the chat adapter. A missing reader would have failed first.
            assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION, interact.error.code)
            assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION, output.error.code)
            assertTrue(!interact.error.message.contains("secret-model"))
            assertEquals(ModelInteractionErrorCodes.CLIENT_CLOSED, closed.error.code)
        } finally {
            runBlocking { client.close() }
        }
    }

    /**
     * Returns the chat adapter for the one binding and rejects a duplicate key.
     */
    @Test
    fun resolverMatchesOnlyTheChatBinding() {
        val adapter = OpenAiChatCompletionAdapter()
        val binding =
            ChatBinding(
                protocol = OpenIdentifier.of("openai.chat.completions"),
                task = OpenIdentifier.of("conversation.generate"),
                adapter = adapter,
            )
        val resolver = chatIntegrationResolver(listOf(binding))
        val matched =
            resolver.resolve(
                chatTarget("vendor-model"),
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                InteractionMode.serverStream,
            )
        val missed =
            resolver.resolve(
                chatTarget("vendor-model", protocol = "protocol.other"),
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                InteractionMode.unary,
            )
        val otherMode =
            resolver.resolve(
                chatTarget("vendor-model"),
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                InteractionMode.of("mode.other"),
            )
        val duplicate =
            assertFailsWith<IllegalArgumentException> {
                chatIntegrationResolver(listOf(binding, binding))
            }

        // The model name does not select the binding. A repeated key fails at creation.
        assertSame(adapter, assertIs<ProcessingResult.Success<TaskProtocolAdapter>>(matched).value)
        assertEquals(
            "No integration binding matches the protocol, task, and mode.",
            assertIs<ProcessingResult.Failure>(missed).error.message,
        )
        assertEquals(
            ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION,
            assertIs<ProcessingResult.Failure>(otherMode).error.code,
        )
        assertEquals("An integration binding key is duplicated.", duplicate.message)
    }

    /**
     * Returns a chat target whose model name is [model].
     */
    private fun chatTarget(
        model: String,
        protocol: String = "openai.chat.completions",
    ): ModelTarget {
        // The service id is fixed. Tests change the protocol or the model name.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of(protocol),
            modelName = model,
        )
    }

    /**
     * Returns a request whose protocol is not the chat binding.
     */
    private fun foreignRequest(): ModelRequest {
        // The model name must not appear in the rejection.
        return ModelRequest(
            chatTarget("secret-model", protocol = "protocol.other"),
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("task.other")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
        )
    }
}

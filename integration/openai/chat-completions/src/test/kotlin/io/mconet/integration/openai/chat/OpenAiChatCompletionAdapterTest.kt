// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OpenAiChatCompletionAdapterTest {
    @Test
    fun delegatesPlanningAndKeepsThePlanInstance() {
        val adapter = OpenAiChatCompletionAdapter()
        val request = sampleRequest()
        assertTrue(
            adapter.supports(
                request.target,
                request.task.descriptor,
                InteractionMode.serverStream,
            ),
        )
        val extension = requireNotNull(InteractionMode.parse("extension.mode"))
        assertFalse(adapter.supports(request.target, request.task.descriptor, extension))
        val prepared =
            assertIs<ProcessingResult.Success<ProtocolExecutionPlan>>(
                adapter.preparePlan(request, InteractionMode.serverStream, CompatibilityPolicy.compatible),
            )
        val built =
            assertIs<ProcessingResult.Success<ProtocolRequestPlan>>(
                adapter.buildRequest(request, prepared.value),
            )
        val body = assertIs<JsonValue.ObjectValue>(built.value.payload.value)
        assertEquals(JsonValue.BooleanValue(true), body["stream"])
        assertSame(prepared.value, built.value.executionPlan)
        assertEquals("openai-chat-completion-adapter", adapter.descriptor.name)
    }
}

private fun sampleRequest(): ModelRequest =
    ModelRequest(
        target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.example"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-test",
            ),
        task =
            ConversationTask(
                descriptor = TaskDescriptor(type = OpenIdentifier.of("conversation.generate")),
                messages = listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
        serviceAccess =
            ServiceAccess(
                endpoint = UriValue.absolute("https://example.test/v1"),
                authorization = AdapterAuthorization,
            ),
    )

private object AdapterAuthorization : io.mconet.core.domain.Authorization {
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.none")
}

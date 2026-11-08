// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Checks that an executable tool keeps the declaration and runs its function.
 */
class ExecutableConversationToolTest {
    /**
     * Passes the argument text through and compares only the declaration.
     */
    @Test
    fun executesTheSuppliedFunction() {
        val schema = JsonValue.ObjectValue.of(listOf("type" to JsonValue.StringValue("object")))
        val name = OpenIdentifier.of("tool.lookup")
        var seen = ""
        val tool =
            ExecutableConversationTool(name, schema, "  ") { arguments ->
                // The double records the text. It does not parse it.
                seen = arguments
                "  result  "
            }
        val returned = runBlocking { tool.execute("  { }  ") }
        val request =
            conversationRequest(
                ConversationRequestInput(
                    target = target(),
                    messages = listOf(ConversationMessage(role = "user", text = "hi")),
                    tools = listOf(tool),
                ),
            )
        val declaration = request.task.tools.single()

        // The declaration matches a tool with no function. The result text is unchanged.
        assertEquals("  result  ", returned)
        assertEquals("  { }  ", seen)
        assertEquals(ConversationTool(name, schema, "  "), tool)
        assertEquals("tool.lookup", declaration.name.value)
        assertEquals(schema, declaration.parameters)
        assertEquals("  ", declaration.description)
    }

    /**
     * Lets a function failure leave this type unchanged.
     */
    @Test
    fun propagatesTheFunctionFailure() {
        val schema = JsonValue.ObjectValue.of(emptyList())
        val tool =
            ExecutableConversationTool(OpenIdentifier.of("tool.lookup"), schema) {
                // The failure is the caller's exception.
                throw IllegalStateException("lookup failed")
            }
        val thrown = assertFailsWith<IllegalStateException> { runBlocking { tool.execute("x") } }

        // The message is the function's message.
        assertEquals("lookup failed", thrown.message)
    }

    /**
     * Returns the target used by the request check.
     */
    private fun target(): ModelTarget {
        // The protocol is stored as supplied. This test does not send.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }
}

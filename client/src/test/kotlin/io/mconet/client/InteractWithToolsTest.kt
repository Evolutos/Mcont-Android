// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.AssistantToolTurn
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.ToolCall
import io.mconet.core.spi.InteractionOptions
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks that tool continuation uses only the registered functions and stops after four calls.
 */
class InteractWithToolsTest {
    /**
     * Runs one registered call and sends the result back without using input tools.
     */
    @Test
    fun continuesOneRegisteredCall() {
        val target = target()
        val call = call("call.1", "tool.lookup", "  { }  ")
        val done = output(target, OutputStatus.completed, emptyList())
        val client = scripted(listOf(asking(target, listOf(call)), done))
        val options = InteractionOptions()
        var seen = ""
        val tool =
            executable("tool.lookup") { arguments ->
                // The double records the argument text.
                seen = arguments
                "  ok  "
            }
        val returned =
            runBlocking {
                interactWithTools(client, input(target, listOf(decoy())), listOf(tool), options)
            }
        val firstTools = client.requests[0].task.tools
        val second = client.requests[1].task
        val assistant = second.messages[1]
        val result = second.messages[2]

        // The decoy declaration is absent. The tool text is the function result.
        assertSame(done, returned)
        assertSame(options, client.options)
        assertEquals("  { }  ", seen)
        assertEquals("tool.lookup", firstTools.single().name.value)
        assertEquals("message.assistant", assistant.role.value)
        assertEquals(listOf(call), assistant.toolCalls)
        assertEquals("message.tool", result.role.value)
        assertEquals("  ok  ", result.text)
        val declared = second.tools.single()
        assertEquals("call.1", result.toolCallId?.value)
        assertEquals("tool.lookup", declared.name.value)
    }

    /**
     * Returns the output when a name is not registered or more than one choice requested calls.
     */
    @Test
    fun returnsWithoutRunningAnUnregisteredOrSplitRequest() {
        val target = target()
        val unknown = asking(target, listOf(call("call.1", "tool.other", "{}")))
        val split =
            output(
                target,
                OutputStatus.requiresAction,
                listOf(turn("one", "call.1"), turn("two", "call.2")),
            )
        var runs = 0
        val tool =
            executable("tool.lookup") {
                // A run would mean a call was accepted.
                runs += 1
                "no"
            }
        val unknownResult = runBlocking { interactWithTools(scripted(listOf(unknown)), input(target), listOf(tool)) }
        val splitResult = runBlocking { interactWithTools(scripted(listOf(split)), input(target), listOf(tool)) }

        // Neither shape executes a function.
        assertSame(unknown, unknownResult)
        assertSame(split, splitResult)
        assertEquals(0, runs)
    }

    /**
     * Returns the fourth model response even though it still asks for a tool.
     */
    @Test
    fun returnsTheFourthResponse() {
        val target = target()
        val asking = asking(target, listOf(call("call.1", "tool.lookup", "{}")))
        val client = scripted(List(4) { asking })
        var runs = 0
        val tool =
            executable("tool.lookup") {
                // Each continued round runs the function once.
                runs += 1
                "ok"
            }
        val returned = runBlocking { interactWithTools(client, input(target), listOf(tool)) }

        // Three rounds ran. The fourth response was not followed by another call.
        assertSame(asking, returned)
        assertEquals(4, client.requests.size)
        assertEquals(3, runs)
    }

    /**
     * Lets the second function failure leave the transcript at the first model response.
     */
    @Test
    fun propagatesAFunctionFailure() {
        val target = target()
        val calls =
            listOf(
                call("call.1", "tool.lookup", "a"),
                call("call.2", "tool.lookup", "b"),
            )
        val client = scripted(listOf(asking(target, calls)))
        val seen = ArrayList<String>()
        val tool =
            executable("tool.lookup") { arguments ->
                // The second argument fails after the first one was recorded.
                seen.add(arguments)
                if (arguments == "b") {
                    throw IllegalStateException("lookup failed")
                }
                "ok"
            }
        val thrown =
            assertFailsWith<IllegalStateException> {
                runBlocking { interactWithTools(client, input(target), listOf(tool)) }
            }

        // The next model call is not made, and the exception is not wrapped.
        assertEquals("lookup failed", thrown.message)
        assertEquals(listOf("a", "b"), seen)
        assertEquals(1, client.requests.size)
    }

    /**
     * Rejects a repeated executable name before the first model call.
     */
    @Test
    fun rejectsADuplicatedToolName() {
        val target = target()
        val client = scripted(emptyList())
        val thrown =
            assertFailsWith<IllegalArgumentException> {
                runBlocking {
                    val tools = listOf(executable("tool.lookup"), executable("tool.lookup"))
                    interactWithTools(client, input(target), tools)
                }
            }

        // No request is built for a duplicated name.
        assertEquals("An executable tool name is duplicated.", thrown.message)
        assertTrue(client.requests.isEmpty())
    }

    /**
     * Returns an interactor that replays [outputs].
     */
    private fun scripted(outputs: List<ModelOutput>): ScriptedInteractor = ScriptedInteractor(outputs)

    /**
     * Returns a user input that declares [tools], which the loop must ignore.
     */
    private fun input(
        target: ModelTarget,
        tools: List<ConversationTool>? = null,
    ): ConversationRequestInput {
        // The user text is fixed so later messages are the continuation.
        return ConversationRequestInput(
            target = target,
            messages = listOf(ConversationMessage(role = "user", text = "hi")),
            tools = tools,
        )
    }

    /**
     * Returns a tool declaration that is not executable.
     */
    private fun decoy(): ConversationTool {
        val schema = JsonValue.ObjectValue.of(emptyList())
        // This declaration would be wrong if the loop read input.tools.
        return ConversationTool(OpenIdentifier.of("tool.decoy"), schema)
    }

    /**
     * Returns an executable tool with [name].
     */
    private fun executable(
        name: String,
        call: suspend (String) -> String = { "ok" },
    ): ExecutableConversationTool {
        val schema = JsonValue.ObjectValue.of(emptyList())
        // The schema is not interpreted. The function is the only implementation.
        return ExecutableConversationTool(OpenIdentifier.of(name), schema, call = call)
    }

    /**
     * Returns one output whose tool turns are [turns].
     */
    private fun output(
        target: ModelTarget,
        status: OutputStatus,
        turns: List<AssistantToolTurn>,
    ): ModelOutput {
        // The text is separate from each turn's text.
        return ModelOutput(target, status, "ask", assistantToolTurns = turns)
    }

    /**
     * Returns a response that asks for [calls] from one choice.
     */
    private fun asking(
        target: ModelTarget,
        calls: List<ToolCall>,
    ): ModelOutput {
        // One turn is the shape the loop is allowed to continue.
        return output(target, OutputStatus.requiresAction, listOf(AssistantToolTurn("ask", calls)))
    }

    /**
     * Returns a turn that asks for [name] once.
     */
    private fun turn(
        text: String,
        name: String,
    ): AssistantToolTurn {
        // The call id differs by the supplied name so two turns stay distinct.
        return AssistantToolTurn(text, listOf(call(name, "tool.lookup", "{}")))
    }

    /**
     * Returns one tool call.
     */
    private fun call(
        id: String,
        name: String,
        arguments: String,
    ): ToolCall {
        // The argument text is stored exactly.
        return ToolCall(
            id = OpenIdentifier.of(id),
            name = OpenIdentifier.of(name),
            arguments = arguments,
        )
    }

    /**
     * Returns the target used by these tests.
     */
    private fun target(): ModelTarget {
        // The protocol is stored as supplied. These tests do not send.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }

    /**
     * Interactor that returns a scripted output for each call.
     */
    private class ScriptedInteractor(
        private val outputs: List<ModelOutput>,
    ) : ModelInteractor {
        /** Requests received, in call order. */
        val requests = ArrayList<ModelRequest>()

        /** Options seen on the latest call. */
        var options: InteractionOptions? = null

        override suspend fun interact(
            request: ModelRequest,
            options: InteractionOptions,
        ): ModelOutput {
            // The script is the whole model. It does not encode or send.
            requests.add(request)
            this.options = options
            return outputs[requests.lastIndex]
        }
    }
}

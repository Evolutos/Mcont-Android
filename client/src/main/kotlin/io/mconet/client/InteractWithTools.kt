// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.AssistantToolTurn
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.spi.InteractionOptions

/**
 * Returns the output of a conversation that may run registered tools.
 *
 * Each round is one [ModelInteractor.interact] call. The declarations and the
 * functions both come from [tools]. [input] tools are not read. A round
 * continues only when the status is `requires_action`, exactly one assistant
 * choice requested calls, and every name is in [tools]. The fourth model
 * response is returned even when it still requests tools. A function failure
 * is thrown as that function threw it, and the transcript is not extended with
 * a partial round.
 */
suspend fun interactWithTools(
    client: ModelInteractor,
    input: ConversationRequestInput,
    tools: List<ExecutableConversationTool>,
    options: InteractionOptions = InteractionOptions(),
): ModelOutput {
    // Duplicate names fail before any model call. The input's own tool list is replaced.
    val registered = toolsByName(tools)
    var current =
        ConversationRequestInput(
            target = input.target,
            messages = input.messages,
            tools = tools,
            serviceAccess = input.serviceAccess,
        )
    var round = 0
    while (true) {
        val output = client.interact(conversationRequest(current), options)
        val turn = continuation(output, registered)
        if (turn == null || round == FOURTH_RESPONSE) {
            return output
        }
        current = withToolResults(current, tools, turn, toolMessages(turn, registered))
        round += 1
    }
}

/**
 * Returns the tools keyed by name.
 *
 * A repeated name is rejected. The map keeps the first occurrence only when
 * the names are unique, which is the same order as [tools].
 */
private fun toolsByName(tools: List<ExecutableConversationTool>): Map<OpenIdentifier, ExecutableConversationTool> {
    val byName = LinkedHashMap<OpenIdentifier, ExecutableConversationTool>()
    for (tool in tools) {
        // put returns the previous tool. A previous tool means the name was repeated.
        require(byName.put(tool.name, tool) == null) {
            "An executable tool name is duplicated."
        }
    }
    return byName
}

/**
 * Returns the single registered tool turn, or null when this output should be returned.
 */
private fun continuation(
    output: ModelOutput,
    tools: Map<OpenIdentifier, ExecutableConversationTool>,
): AssistantToolTurn? {
    val turns = output.assistantToolTurns
    if (output.status != OutputStatus.requiresAction || turns.size != 1) {
        return null
    }
    val turn = turns.single()
    val registered = turn.toolCalls.all { call -> call.name in tools }
    if (!registered) {
        return null
    }
    return turn
}

/**
 * Runs [turn] serially and returns one tool message per call.
 *
 * A thrown function stops the round. Messages built for earlier calls in this
 * round are discarded with the stack.
 */
private suspend fun toolMessages(
    turn: AssistantToolTurn,
    tools: Map<OpenIdentifier, ExecutableConversationTool>,
): List<ConversationMessage> {
    val messages = ArrayList<ConversationMessage>(turn.toolCalls.size)
    for (call in turn.toolCalls) {
        // The argument text is not parsed. The result text is not trimmed.
        val result = tools.getValue(call.name).execute(call.arguments)
        messages.add(ConversationMessage(role = "tool", text = result, toolCallId = call.id.value))
    }
    return messages
}

/**
 * Returns the next request input after [turn] and its tool results.
 *
 * [tools] is the original executable list, so the next model call sees those
 * declarations rather than the tools stored on the first input.
 */
private fun withToolResults(
    current: ConversationRequestInput,
    tools: List<ExecutableConversationTool>,
    turn: AssistantToolTurn,
    results: List<ConversationMessage>,
): ConversationRequestInput {
    val assistant = ConversationMessage(role = "assistant", text = turn.text, toolCalls = turn.toolCalls)
    val messages = ArrayList<ConversationMessage>(current.messages.size + 1 + results.size)
    messages.addAll(current.messages)
    messages.add(assistant)
    messages.addAll(results)
    return ConversationRequestInput(
        target = current.target,
        messages = messages,
        tools = tools,
        serviceAccess = current.serviceAccess,
    )
}

/** Zero-based index of the fourth model response. That response is not followed by tool execution. */
private const val FOURTH_RESPONSE: Int = 3

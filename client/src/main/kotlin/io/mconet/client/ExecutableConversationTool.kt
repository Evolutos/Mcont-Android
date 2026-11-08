// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.OpenIdentifier

/**
 * A conversation tool that can run when the model asks for it.
 *
 * The name, schema, and description are the [ConversationTool] declaration.
 * [execute] receives the argument text exactly and returns the text that a
 * later tool message can carry. This type does not parse the arguments, send
 * the function, or decide when to call it.
 */
class ExecutableConversationTool(
    name: OpenIdentifier,
    parameters: JsonValue.ObjectValue,
    description: String? = null,
    private val call: suspend (argumentsText: String) -> String,
) : ConversationTool(name, parameters, description) {
    /**
     * Returns the text produced for [argumentsText].
     *
     * [argumentsText] is not trimmed or parsed. A failure from the function is
     * thrown as that function threw it.
     */
    suspend fun execute(argumentsText: String): String {
        // The text is the model argument string, not a decoded JSON value.
        return call(argumentsText)
    }
}

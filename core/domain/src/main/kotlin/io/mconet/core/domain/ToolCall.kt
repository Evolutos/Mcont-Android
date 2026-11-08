// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One function call requested by an assistant turn or answered by a tool turn.
 *
 * [id] links a later tool result to this call. [name] is the declared function
 * the model selected. [arguments] is the raw argument text. The text is not
 * parsed, repaired, or executed, so invalid JSON remains the original text.
 */
data class ToolCall(
    /** Call identity that a later tool result repeats. */
    val id: OpenIdentifier,
    /** Declared function name selected by the model. */
    val name: OpenIdentifier,
    /** Raw argument text, preserved exactly. */
    val arguments: String,
)

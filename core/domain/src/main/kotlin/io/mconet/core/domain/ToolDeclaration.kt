// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One function the model may ask the application to run.
 *
 * [name] is the identifier the model uses to select the function.
 * [description] is guidance for the model and is absent when null. A supplied
 * description is kept exactly, including spaces and the empty string.
 * [parameters] is a JSON Schema object stored as JSON. The schema is not
 * interpreted, and this value does not carry an implementation.
 */
data class ToolDeclaration(
    /** Function name the model uses when it asks for this tool. */
    val name: OpenIdentifier,
    /** JSON Schema object describing the function arguments. */
    val parameters: JsonValue.ObjectValue,
    /** Guidance shown to the model, when the caller supplied it. */
    val description: String? = null,
)

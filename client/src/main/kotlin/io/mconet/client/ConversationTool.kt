// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.OpenIdentifier

/**
 * One function the model may ask for.
 *
 * [name] is the identifier the model uses. [description] is guidance and is
 * absent when null. A supplied description is kept exactly, including spaces
 * and the empty string. [parameters] is a JSON Schema object. The schema is
 * not interpreted, and this declaration does not carry a function to call.
 */
data class ConversationTool(
    /** Function name the model uses when it asks for this tool. */
    val name: OpenIdentifier,
    /** JSON Schema object describing the function arguments. */
    val parameters: JsonValue.ObjectValue,
    /** Guidance shown to the model, when the caller supplied it. */
    val description: String? = null,
)

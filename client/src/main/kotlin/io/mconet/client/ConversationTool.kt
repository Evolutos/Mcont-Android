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
 * not interpreted. This declaration does not carry a function to call. A
 * subclass may add one. Equality compares only these three fields.
 */
open class ConversationTool(
    /** Function name the model uses when it asks for this tool. */
    val name: OpenIdentifier,
    /** JSON Schema object describing the function arguments. */
    val parameters: JsonValue.ObjectValue,
    /** Guidance shown to the model, when the caller supplied it. */
    val description: String? = null,
) {
    /**
     * Compares the name, schema, and description.
     */
    override fun equals(other: Any?): Boolean {
        // A function added by a subclass is not part of the declaration.
        if (other !is ConversationTool) {
            return false
        }
        return name == other.name && parameters == other.parameters && description == other.description
    }

    /**
     * Hashes the name, schema, and description.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(name, parameters, description)
    }

    /**
     * Returns the name, schema, and description.
     */
    override fun toString(): String {
        // The description is the declaration. It does not include a function.
        return "ConversationTool(name=$name, parameters=$parameters, description=$description)"
    }
}

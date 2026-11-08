// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ServiceAccess

/**
 * Inputs for one convenience conversation request.
 *
 * [target] and [messages] are required. [messages] keeps the caller order.
 * [tools] and [serviceAccess] are absent when null. A supplied tool list,
 * including an empty one, is snapshotted. This value does not read a client
 * default, build a model request, or send one.
 */
class ConversationRequestInput private constructor(
    val target: ModelTarget,
    val messages: List<ConversationMessage>,
    val tools: List<ConversationTool>?,
    val serviceAccess: ServiceAccess?,
) {
    /**
     * Compares the target, messages, tools, and service access.
     */
    override fun equals(other: Any?): Boolean {
        // A missing tool list matches only another missing list.
        if (other !is ConversationRequestInput) {
            return false
        }
        return target == other.target &&
            messages == other.messages &&
            tools == other.tools &&
            serviceAccess == other.serviceAccess
    }

    /**
     * Hashes the target, messages, tools, and service access.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(target, messages, tools, serviceAccess)
    }

    /**
     * Returns the target and the sizes of the stored lists.
     */
    override fun toString(): String {
        // The text does not include message bodies or a credential.
        val toolCount = tools?.size
        return "ConversationRequestInput(target=$target, messages=${messages.size}, tools=$toolCount)"
    }

    /**
     * Builds one convenience request input.
     */
    companion object {
        /**
         * Returns an input that snapshots [messages] and [tools].
         *
         * A null [tools] or [serviceAccess] stays null. [messages] may be empty;
         * this function does not decide whether a task can be built from it.
         */
        operator fun invoke(
            target: ModelTarget,
            messages: List<ConversationMessage>,
            tools: List<ConversationTool>? = null,
            serviceAccess: ServiceAccess? = null,
        ): ConversationRequestInput {
            // copyOf detaches both lists from lists the caller can still modify.
            return ConversationRequestInput(
                target,
                java.util.List.copyOf(messages),
                tools?.let { declared -> java.util.List.copyOf(declared) },
                serviceAccess,
            )
        }
    }
}

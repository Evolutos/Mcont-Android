// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * One model interaction requested by a caller.
 *
 * [target] and [task] are required. [serviceAccess] is absent when null, which
 * means this request did not supply its own access layer. The request does not
 * fill either field from a client default.
 */
data class ModelRequest(
    /** Service, protocol, and model selected for this interaction. */
    val target: ModelTarget,
    /** Conversation work to perform. */
    val task: ConversationTask,
    /** Access layer supplied on this request, when the caller gave one. */
    val serviceAccess: ServiceAccess? = null,
)

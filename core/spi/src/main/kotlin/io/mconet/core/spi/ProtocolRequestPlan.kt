// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Unencoded protocol payload paired with the plan that produced it.
 *
 * [payload] is still an [ErasedRuntimeValue]. This type does not encode it,
 * authorize a request, or send it. [executionPlan] is the plan instance supplied
 * by the caller, not a copy.
 */
data class ProtocolRequestPlan(
    /** Protocol payload waiting to be encoded. */
    val payload: ErasedRuntimeValue,
    /** Plan that governed this payload. */
    val executionPlan: ProtocolExecutionPlan,
)

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertSame

/**
 * Checks that a request plan keeps the payload unencoded and the execution plan by reference.
 */
class ProtocolRequestPlanTest {
    /**
     * Stores the supplied plan instance and the erased payload.
     */
    @Test
    fun keepsThePlanReferenceAndTheUnencodedPayload() {
        val plan = samplePlan()
        val payload =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of("protocol.openai.chat-request"),
                value = "{",
            )
        val requestPlan = ProtocolRequestPlan(payload, plan)

        // The payload text is not turned into bytes, and the plan object is the same instance.
        assertSame(payload, requestPlan.payload)
        assertSame("{", requestPlan.payload.value)
        assertSame(plan, requestPlan.executionPlan)
    }
}

/**
 * Returns one execution plan for the request-plan test.
 */
private fun samplePlan(): ProtocolExecutionPlan {
    // The values are only present so the request plan has a real plan to reference.
    return ProtocolExecutionPlan(
        method = "POST",
        path = "/v1/chat",
        primaryMediaType = "application/json",
        structuredSuffix = "json",
        requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
        successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
        errorTypeId = OpenIdentifier.of("json.value"),
        capabilities = emptySet(),
        bodySigningMode = "none",
    )
}

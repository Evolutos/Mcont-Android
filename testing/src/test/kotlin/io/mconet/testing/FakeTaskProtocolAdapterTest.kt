// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks that an adapter's support flag can be turned off.
 */
class FakeTaskProtocolAdapterTest {
    /**
     * Reports the configured flag for the same target, task, and mode.
     */
    @Test
    fun reportsTheConfiguredSupportFlag() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-4",
            )
        val task = TaskDescriptor(OpenIdentifier.of("conversation.generate"))
        val disabled = adapter(supported = false)
        val enabled = adapter(supported = true)

        // The same call is rejected or accepted only because the flag differs.
        assertFalse(disabled.supports(target, task, InteractionMode.unary))
        assertTrue(enabled.supports(target, task, InteractionMode.serverStream))
    }
}

/**
 * Returns an adapter with the given support flag and fixed scripted results.
 */
private fun adapter(supported: Boolean): FakeTaskProtocolAdapter {
    // The plan and parse exist so the adapter is complete. This test reads only the flag.
    return FakeTaskProtocolAdapter(
        supported = supported,
        plan =
            ProtocolExecutionPlan(
                method = "POST",
                path = "/v1/chat",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
                requestTypeId = OpenIdentifier.of("protocol.request"),
                successTypeId = OpenIdentifier.of("protocol.response"),
                errorTypeId = OpenIdentifier.of("json.value"),
                capabilities = emptySet(),
                bodySigningMode = "none",
            ),
        parsed = ParsedTaskResponse("parsed"),
        failure =
            ModelInteractionError(
                code = "invalid_response_payload",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.decoding,
                message = "The error payload was not usable.",
            ),
    )
}

// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Checks that an integration resolver can return a failure.
 */
class FakeModelIntegrationResolverTest {
    /**
     * Returns the configured failure for a complete call.
     */
    @Test
    fun returnsAFailure() {
        val error =
            ModelInteractionError(
                code = "component_not_found",
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.resolution,
                message = "No adapter was selected.",
            )
        val resolver = FakeModelIntegrationResolver(ProcessingResult.Failure(error))
        val resolved =
            resolver.resolve(
                ModelTarget(
                    serviceId = OpenIdentifier.of("service.chat"),
                    protocolId = OpenIdentifier.of("openai.chat.completions"),
                    modelName = "gpt-4",
                ),
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                InteractionMode.unary,
            )

        // The failure is the configured error. No adapter is produced.
        assertEquals(error, assertIs<ProcessingResult.Failure>(resolved).error)
    }
}

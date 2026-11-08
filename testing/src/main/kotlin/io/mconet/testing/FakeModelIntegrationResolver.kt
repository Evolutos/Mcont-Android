// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ModelIntegrationResolver
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * Integration resolver that returns a configured result.
 *
 * [resolve] returns that result for every call. The result may be a failure.
 * This resolver does not prepare a plan, read a credential, or send a request.
 */
class FakeModelIntegrationResolver(
    private val result: ProcessingResult<TaskProtocolAdapter>,
) : ModelIntegrationResolver {
    /**
     * Identity of this test resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "integration.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the configured result.
     */
    override fun resolve(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): ProcessingResult<TaskProtocolAdapter> {
        // The configured result is used as supplied, including a failure. The call is not sent.
        return result
    }
}

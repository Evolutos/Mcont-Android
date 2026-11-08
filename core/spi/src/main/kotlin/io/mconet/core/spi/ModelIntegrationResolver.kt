// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TaskDescriptor

/**
 * Selects the protocol adapter for one target, task, and mode.
 *
 * [resolve] returns that adapter or a failure. It does not prepare a plan,
 * encode a payload, read a credential, or send a request.
 */
interface ModelIntegrationResolver : RuntimeComponent {
    /**
     * Returns the adapter for [target], [task], and [mode].
     */
    fun resolve(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): ProcessingResult<TaskProtocolAdapter>
}

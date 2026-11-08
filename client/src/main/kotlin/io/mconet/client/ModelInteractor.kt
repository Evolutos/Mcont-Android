// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.spi.InteractionOptions

/**
 * One request/response model call.
 *
 * [interact] runs the supplied request once and returns the assembled output.
 * A missing [options] value uses [InteractionOptions] defaults. This interface
 * does not stream, close resources, or keep message history.
 */
interface ModelInteractor {
    /**
     * Returns the output of one call.
     *
     * [request] is not modified. [options] applies only to this call.
     */
    suspend fun interact(
        request: ModelRequest,
        options: InteractionOptions = InteractionOptions(),
    ): ModelOutput
}

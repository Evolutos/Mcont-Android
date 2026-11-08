// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelRequest
import io.mconet.core.spi.InteractionOptions

/**
 * Client that can make a unary call, open a text stream, and close.
 *
 * [stream] returns a [TextStreamInteraction] that has not started. [close]
 * rejects later calls. This interface does not install components or own an
 * HTTP engine. An implementation supplies those.
 */
interface ModelClient : ModelInteractor {
    /**
     * Returns a text stream for [request].
     *
     * The returned interaction has not read a response. [options] applies only
     * to the execution that the first collector or [TextStreamInteraction.output]
     * starts. A missing [options] value uses [InteractionOptions] defaults.
     */
    fun stream(
        request: ModelRequest,
        options: InteractionOptions = InteractionOptions(),
    ): TextStreamInteraction

    /**
     * Rejects new calls and releases resources this client created.
     *
     * A second call has no further effect. Resources supplied by the caller
     * stay open.
     */
    suspend fun close()
}

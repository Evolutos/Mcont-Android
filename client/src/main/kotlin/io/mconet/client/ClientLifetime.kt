// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Closed flag and the resources this client created.
 *
 * [close] is idempotent. The first call marks the client closed and then runs
 * [closeOwnedResources]. A later call does not run that action again. Injected
 * transports and credential sources are not passed here, so they stay open.
 * [requireOpen] fails with [ModelInteractionErrorCodes.CLIENT_CLOSED] after the
 * flag is set. This type does not block and does not call `runBlocking`.
 */
internal class ClientLifetime(
    private val closeOwnedResources: suspend () -> Unit,
) {
    private val closed = AtomicBoolean(false)

    /**
     * Returns whether [close] has started.
     *
     * The flag becomes true before owned resources are released, so a new call
     * is rejected even if that release is still running.
     */
    fun isClosed(): Boolean {
        // The atomic read is the only source of the closed state.
        return closed.get()
    }

    /**
     * Rejects a new call when this client is closed.
     *
     * An open client returns without reading a credential or sending a request.
     *
     * @throws ModelInteractionException with [ModelInteractionErrorCodes.CLIENT_CLOSED]
     * after [close] has started.
     */
    fun requireOpen() {
        // The check is local. It does not decide which resources this client owns.
        if (isClosed()) {
            throw ModelInteractionException(clientClosedError())
        }
    }

    /**
     * Closes this client once.
     *
     * The first caller marks it closed and then releases owned resources. A
     * second caller returns immediately. [CancellationException] from the
     * release is not wrapped.
     */
    suspend fun close() {
        // The flag wins the race. Only one caller reaches the owned release.
        if (!closed.compareAndSet(false, true)) {
            return
        }
        closeOwnedResources()
    }
}

/**
 * Returns the failure for a call that starts after the client has closed.
 *
 * The message does not include the request. No model call has been made.
 */
internal fun clientClosedError(): ModelInteractionError {
    // Validation is the stage that refuses a new call. The text matches the stream gate.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.CLIENT_CLOSED,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = "The client is closed and cannot accept a new request.",
    )
}

// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelOutput
import kotlinx.coroutines.flow.Flow

/**
 * Incremental text and the assembled output of one server stream.
 *
 * [events] and [output] share one response read. Waiting on [output] does not
 * require the caller to collect [events]. This interface does not start that
 * read and does not decide what a second collection does. An implementation
 * owns the single execution.
 */
interface TextStreamInteraction {
    /**
     * Text fragments in arrival order.
     *
     * A successful read completes this flow after the last fragment. A failed
     * read fails this flow with the same error [output] throws.
     */
    val events: Flow<TextStreamEvent>

    /**
     * Returns the assembled output of the shared read.
     *
     * The call waits for that read. It does not collect [events] and does not
     * start a second model request.
     */
    suspend fun output(): ModelOutput
}

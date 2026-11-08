// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * Builds the unencoded protocol payload for [request] and the validated [plan].
 *
 * [TaskProtocolAdapter.buildRequest] is called once. Its failure is thrown
 * unchanged. The returned payload is kept. A plan instance returned beside that
 * payload is not used; later stages keep [plan].
 *
 * @throws ModelInteractionException when the adapter cannot build the payload.
 */
internal fun buildProtocolRequest(
    adapter: TaskProtocolAdapter,
    request: ModelRequest,
    plan: ProtocolExecutionPlan,
): ErasedRuntimeValue {
    // Images are already inline on this request. The adapter does not fetch them again.
    val built =
        when (val result = adapter.buildRequest(request, plan)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(result.error)
            is ProcessingResult.Success -> result.value
        }
    // The validated plan stays in force even when the return value carries another plan.
    return built.payload
}

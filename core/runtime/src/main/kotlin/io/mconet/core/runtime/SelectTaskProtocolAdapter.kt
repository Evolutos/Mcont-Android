// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter

/**
 * Selects the protocol adapter for one call.
 *
 * An adapter in [options] replaces an adapter in [client]. That adapter is
 * asked [TaskProtocolAdapter.supports] once, using the request target, the
 * request task descriptor, and [mode]. A false result fails with
 * [ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION] and does not call
 * a resolver or [TaskProtocolAdapter.preparePlan]. A true result keeps that
 * adapter and does not call a resolver. When neither layer has an adapter, the
 * resolver is taken from [options] and then [client]. When both are absent the
 * failure is [ModelInteractionErrorCodes.MISSING_MODEL_INTEGRATION]. A resolver
 * failure is returned unchanged. This function does not prepare a plan.
 *
 * @throws ModelInteractionException when no integration can be selected or the
 * injected adapter does not support the call.
 */
internal fun selectTaskProtocolAdapter(
    request: ModelRequest,
    mode: InteractionMode,
    options: RuntimeComponents,
    client: RuntimeComponents,
): TaskProtocolAdapter {
    // A direct adapter is final. The resolver is not a fallback when supports is false.
    val adapter = options.taskProtocolAdapter ?: client.taskProtocolAdapter
    if (adapter != null) {
        val supported = adapter.supports(request.target, request.task.descriptor, mode)
        if (!supported) {
            throw ModelInteractionException(unsupportedAdapter())
        }
        return adapter
    }

    // No direct adapter remains, so the resolver is the only other source.
    val resolver =
        options.modelIntegrationResolver
            ?: client.modelIntegrationResolver
            ?: throw ModelInteractionException(missingIntegration())
    return when (val resolved = resolver.resolve(request.target, request.task.descriptor, mode)) {
        is ProcessingResult.Failure -> throw ModelInteractionException(resolved.error)
        is ProcessingResult.Success -> resolved.value
    }
}

/**
 * Returns the failure for an injected adapter that rejected the call.
 *
 * The message does not include the protocol id, task type, or mode.
 */
private fun unsupportedAdapter(): ModelInteractionError {
    // The adapter already answered. A resolver must not get a second chance.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION,
        category = ErrorCategory.unsupportedFeature,
        phase = InteractionPhase.resolution,
        message = "The directly injected protocol adapter does not support this interaction.",
    )
}

/**
 * Returns the failure for a call that has neither an adapter nor a resolver.
 */
private fun missingIntegration(): ModelInteractionError {
    // Absence of both sources is a configuration failure, not an unsupported protocol.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.MISSING_MODEL_INTEGRATION,
        category = ErrorCategory.invalidComponentConfiguration,
        phase = InteractionPhase.resolution,
        message = "An interaction requires a protocol adapter or an integration resolver.",
    )
}

// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ResponseByteLimits
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import io.mconet.core.spi.ServiceAccessResolver
import io.mconet.core.spi.TaskProtocolAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Runs one prepared interaction and returns the assembled model output.
 *
 * [prepareInteraction] completes authorization before any model send. A unary
 * call then sends the authorized request, decodes with the decoder fixed
 * before that send, and parses with the selected adapter. A server stream
 * opens when the transport can, and otherwise sends once and reads that body
 * as one frame. Its success path does not use the success decoder.
 *
 * After a send is attempted, one `interaction.completed` or `interaction.failed`
 * observation is published when [InteractionOptions.monitor] is present.
 * [InteractionOptions.releaseResponse] then runs, including when decoding or
 * parsing fails. [InteractionOptions.releaseContext] runs when the call ends,
 * including when preparation fails. [CancellationException] is rethrown and
 * does not become a failure observation. No global scope is started.
 *
 * @throws ModelInteractionException when preparation fails, the transport
 * cannot complete the call, the response cannot be decoded or parsed, or the
 * transport outcome is not a unary success or service error.
 * @throws kotlinx.coroutines.CancellationException when the caller is cancelled.
 */
suspend fun execute(
    request: ModelRequest,
    options: InteractionOptions,
    defaultMode: InteractionMode,
    clientConfiguration: ModelClientConfiguration = ModelClientConfiguration(),
    integrationServiceAccess: ServiceAccess? = null,
    componentSources: ExecutionComponentSources = ExecutionComponentSources(),
): ModelOutput {
    try {
        // Preparation stops on its own failures. A cancelled caller does not send.
        val prepared =
            prepareInteraction(
                request,
                options,
                defaultMode,
                clientConfiguration,
                integrationServiceAccess,
                componentSources,
            )
        coroutineContext.ensureActive()
        return finishInteraction(prepared, options.releaseResponse)
    } finally {
        // The call context is released after success, failure, and cancellation.
        options.releaseContext?.invoke()
    }
}

/**
 * Sends the prepared call, publishes one terminal observation, and releases the response.
 *
 * A server stream is not sent through the unary path. [CancellationException]
 * is rethrown without a failure observation. [releaseResponse] runs after the
 * observation, including when decoding fails.
 */
private suspend fun finishInteraction(
    prepared: PreparedInteraction,
    releaseResponse: (suspend () -> Unit)?,
): ModelOutput {
    try {
        // The stream branch opens. Unary send is only for a unary call.
        val output =
            if (prepared.mode == InteractionMode.serverStream) {
                executeServerStream(prepared)
            } else {
                executeUnary(prepared)
            }
        publishTerminal(prepared.options.monitor, completedEvent(output))
        return output
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failed: ModelInteractionException) {
        // The failure observation does not copy the exception text.
        publishTerminal(prepared.options.monitor, failedEvent(failed))
        throw failed
    } finally {
        // Decode and parse failures still reach this release. No global scope is used.
        releaseResponse?.invoke()
    }
}

/**
 * Prepares one interaction through authorization and does not send it.
 *
 * The request is normalized first. [options] then supplies the mode, the
 * compatibility strategy, and any byte ceiling the caller set. A missing mode
 * uses [defaultMode]. A missing strategy uses [CompatibilityPolicy.compatible].
 * A missing ceiling uses [ResponseByteLimits]. The request target and task stay
 * on the request and are not replaced from [clientConfiguration].
 *
 * Service access is resolved after the adapter is selected. The call resolver
 * replaces the client resolver, and either one replaces [DefaultServiceAccessResolver].
 * The default merger is not run after an injected resolver. [integrationServiceAccess]
 * is the lowest of the four layers and is null when the caller omitted it. The
 * merged access is written onto a request copy. The caller's request is not
 * modified, and no credential is read.
 *
 * [TaskProtocolAdapter.preparePlan] then runs once on that copy. A failure is
 * thrown as returned. After a plan is produced, a mode other than
 * [InteractionMode.unary] or [InteractionMode.serverStream] fails with
 * [ModelInteractionErrorCodes.UNSUPPORTED_INTERACTION_MODE]. The encoder, both
 * decoders, and the transport are then selected. [componentSources] supplies
 * the integration tier and the SDK defaults. An explicit interaction or client
 * instance is kept even when a lower tier also has one. Its port must then
 * match the plan, and every plan capability must be declared by one of those
 * four components. The plan media type is not required to be JSON. The
 * execution snapshot is then frozen. Request images are read after that
 * snapshot and before any credential: inline bytes are copied, a data URI is
 * decoded locally, and an http(s) URI uses [ModelClientConfiguration.imageSourceReader]
 * with [ModelClientConfiguration.maxImageBytes]. An empty catalog is not read.
 * [TaskProtocolAdapter.buildRequest] then runs once on that request and the
 * validated plan. The payload is kept. A different plan in the return value
 * does not replace the validated plan. The selected encoder then encodes that
 * payload and does not receive the plan. The validated plan's body-signing
 * mode must then be `none`. Any other mode fails with
 * [ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING] before the selected
 * handler is applied. When the mode is `none`, that handler's `apply` runs
 * once. The runtime does not read a credential. A handler failure that is
 * already a model interaction error is rethrown. Any other failure becomes
 * `authorization_failed` in the authorization phase, and its message is not
 * copied. A returned header that contains NUL, CR, or LF fails before send.
 *
 * An already cancelled caller stops with [kotlinx.coroutines.CancellationException].
 * A deadline that is already due stops with a timeout error. A server stream
 * with no reader then stops with [ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER]
 * before an adapter can be asked whether it supports the call. Neither path
 * sends a model request. A future deadline is kept for the later transport context.
 *
 * @throws ModelInteractionException when the request structure is invalid, the
 * deadline has expired, resolved access is incomplete, planning fails, or the
 * mode is outside unary and server stream, or one of the four roles cannot
 * be filled by a single component, a selected port does not match the plan, a
 * required capability is absent, a request image cannot be stored, the plan
 * asks for a body-signing mode other than `none`, or applying the selected
 * handler fails.
 * @throws kotlinx.coroutines.CancellationException when the caller is already cancelled.
 */
internal suspend fun prepareInteraction(
    request: ModelRequest,
    options: InteractionOptions,
    defaultMode: InteractionMode,
    clientConfiguration: ModelClientConfiguration = ModelClientConfiguration(),
    integrationServiceAccess: ServiceAccess? = null,
    componentSources: ExecutionComponentSources = ExecutionComponentSources(),
): PreparedInteraction {
    // An already cancelled caller stops before validation or any later send.
    coroutineContext.ensureActive()
    val normalizedRequest =
        when (val normalized = normalizeInteractionRequest(request)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(normalized.error)
            is ProcessingResult.Success -> normalized.value
        }
    // Cancellation during the structural check still stops before a model request.
    coroutineContext.ensureActive()

    // Mode, policy, and ceilings are call settings. They do not rewrite the target or task.
    val resolved =
        resolveIntegration(
            normalizedRequest,
            options,
            clientConfiguration,
            integrationServiceAccess,
            resolveCallSettings(options, defaultMode),
        )
    // The mode gate has passed. Only the four single-value roles use this precedence.
    val selected = selectExecutionComponents(options.components, clientConfiguration.components, componentSources)
    // A mismatched explicit port fails here. A lower-priority component is not selected instead.
    validateExecutionContracts(resolved.executionPlan, selected)
    val executionComponents =
        freezeExecutionSnapshot(
            resolved.settings.mode,
            resolved.taskProtocolAdapter,
            resolved.serviceAccessResolver,
            selected,
            resolved.serverStreamReader,
            options.components,
            clientConfiguration.components,
            resolved.executionPlan,
        )
    // Images and the unencoded payload come after the snapshot and before any credential.
    return assemblePreparedInteraction(
        request,
        resolved,
        selected,
        executionComponents,
        clientConfiguration,
        options,
    )
}

/**
 * Returns the plan from one [TaskProtocolAdapter.preparePlan] call.
 *
 * The adapter receives [request], [mode], and [policy] and is not called again.
 * Its failure is thrown unchanged. A successful plan is kept only for
 * [InteractionMode.unary] and [InteractionMode.serverStream].
 *
 * @throws ModelInteractionException when planning fails or [mode] is outside those two.
 */
internal fun prepareExecutionPlan(
    adapter: TaskProtocolAdapter,
    request: ModelRequest,
    mode: InteractionMode,
    policy: CompatibilityPolicy,
): ProtocolExecutionPlan {
    // Planning sees the merged request. A failure stops before the mode gate.
    val plan =
        when (val prepared = adapter.preparePlan(request, mode, policy)) {
            is ProcessingResult.Failure -> throw ModelInteractionException(prepared.error)
            is ProcessingResult.Success -> prepared.value
        }
    if (mode != InteractionMode.unary && mode != InteractionMode.serverStream) {
        throw ModelInteractionException(unsupportedInteractionMode())
    }
    return plan
}

/**
 * Returns the failure for a mode this release does not execute.
 *
 * The message names the two supported modes and does not repeat the rejected id.
 */
private fun unsupportedInteractionMode(): ModelInteractionError {
    // Validation is the stage that rejects the mode after a plan exists.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.UNSUPPORTED_INTERACTION_MODE,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = "Text interaction supports unary and server_stream.",
    )
}

/**
 * Returns the access produced by [resolver].
 *
 * A failure is thrown unchanged. The request is not modified and no second
 * merge is applied to a successful result.
 *
 * @throws ModelInteractionException when [resolver] returns a failure.
 */
internal fun resolveServiceAccess(
    resolver: ServiceAccessResolver,
    request: ModelRequest,
    options: InteractionOptions,
    clientConfiguration: ModelClientConfiguration,
    integrationServiceAccess: ServiceAccess?,
): ServiceAccess {
    // The four arguments are the documented layers, from highest to lowest.
    return when (
        val resolved =
            resolver.resolve(
                options.serviceAccessOverride,
                request.serviceAccess,
                clientConfiguration.defaultServiceAccess,
                integrationServiceAccess,
            )
    ) {
        is ProcessingResult.Failure -> throw ModelInteractionException(resolved.error)
        is ProcessingResult.Success -> resolved.value
    }
}

/**
 * Returns the access resolver for this call.
 *
 * The call slot replaces the client slot. When both are absent, the built-in
 * merger is used. The selected resolver is the only one invoked.
 */
internal fun selectServiceAccessResolver(
    options: RuntimeComponents,
    client: RuntimeComponents,
): ServiceAccessResolver {
    // A new default instance is stateless. It is not combined with another resolver.
    return options.serviceAccessResolver ?: client.serviceAccessResolver ?: DefaultServiceAccessResolver()
}

/**
 * Returns the reader for a server stream, or `null` for every other mode.
 *
 * Options replace the client reader. A server stream with neither reader fails
 * before adapter selection. A reader configured for another mode is not kept,
 * because the execution snapshot allows a reader only for a server stream.
 *
 * @throws ModelInteractionException when a server stream has no reader.
 */
internal fun resolveServerStreamReader(
    mode: InteractionMode,
    options: RuntimeComponents,
    client: RuntimeComponents,
): ServerStreamReader? {
    // Unary and extension modes are not server streams, so they do not fail here.
    if (mode != InteractionMode.serverStream) {
        return null
    }
    // The call-level reader replaces the client reader. There is no third source.
    return options.serverStreamReader ?: client.serverStreamReader ?: throw ModelInteractionException(
        missingServerStreamReader(),
    )
}

/**
 * Returns the failure for a server stream that has no reader.
 *
 * The message does not name a component instance. No adapter has been called.
 */
internal fun missingServerStreamReader(): ModelInteractionError {
    // Resolution is the stage that notices the missing reader, before planning.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER,
        category = ErrorCategory.invalidComponentConfiguration,
        phase = InteractionPhase.resolution,
        message = "Text streaming requires a server stream reader.",
    )
}

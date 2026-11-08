// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.runtime.execute
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServerStreamReader
import kotlinx.coroutines.flow.Flow

/**
 * Returns a client that uses only [configuration].
 *
 * No chat adapter, server-stream reader, or image reader is installed. The
 * client's default target and service access are the values in [configuration]
 * and are not taken from anywhere else. [ModelClient.interact] calls the
 * runtime with `unary` when the call does not set a mode. [ModelClient.stream]
 * returns an unstarted [TextStreamExecution] and uses `server_stream` when the
 * call does not set a mode. A supplied [InteractionOptions.mode] wins.
 * [ModelClient.close] rejects later calls. This factory does not create an
 * HTTP client, so close does not release one.
 */
fun modelClient(configuration: ModelClientConfiguration): ModelClient {
    // No owned engine exists. Close only flips the flag that rejects new calls.
    return ConfiguredModelClient(configuration, ClientLifetime {})
}

/**
 * Client whose calls go through the runtime and whose stream starts once.
 *
 * The configuration is not copied into a second component set. Close uses the
 * supplied lifetime and does not close a transport stored in the configuration.
 */
internal class ConfiguredModelClient(
    private val configuration: ModelClientConfiguration,
    private val lifetime: ClientLifetime,
) : ModelClient {
    /**
     * Runs one runtime call when this client is open.
     *
     * The mode is [InteractionOptions.mode] or [InteractionMode.unary]. The
     * runtime receives [configuration] unchanged.
     */
    override suspend fun interact(
        request: ModelRequest,
        options: InteractionOptions,
    ): ModelOutput {
        // A closed client fails before the runtime can read a credential or send.
        lifetime.requireOpen()
        return execute(request, options, options.mode ?: InteractionMode.unary, configuration)
    }

    /**
     * Returns an unstarted stream for [request].
     *
     * The first collection or [TextStreamInteraction.output] checks the closed
     * flag again and then runs one runtime call. Text emitted by the selected
     * reader is forwarded into that stream. A missing reader is left missing.
     */
    override fun stream(
        request: ModelRequest,
        options: InteractionOptions,
    ): TextStreamInteraction {
        // Construction does not send. The closed flag is read when the stream starts.
        return TextStreamExecution(closed = lifetime::isClosed) { onText ->
            // The flag is read again here. A client closed after stream() returns does not send.
            lifetime.requireOpen()
            val mode = options.mode ?: InteractionMode.serverStream
            val call =
                if (mode == InteractionMode.serverStream) {
                    options.forwardingText(configuration, onText)
                } else {
                    options
                }
            execute(request, call, mode, configuration)
        }
    }

    /**
     * Rejects new calls.
     *
     * This client did not create an HTTP client, so there is nothing else to close.
     */
    override suspend fun close() {
        // The lifetime is idempotent. An injected transport stays open.
        lifetime.close()
    }
}

/**
 * Returns [this] with a reader that also emits text to [onText].
 *
 * The call reader wins over the client reader. When neither exists, the
 * options stay unchanged so the runtime can report the missing reader.
 */
private fun InteractionOptions.forwardingText(
    configuration: ModelClientConfiguration,
    onText: (String) -> Unit,
): InteractionOptions {
    // A wrapper is only needed when a reader will actually be selected.
    val reader = components.serverStreamReader ?: configuration.components.serverStreamReader ?: return this
    return copy(components = components.replacingReader(TextForwardingReader(reader, onText)))
}

/**
 * Returns this layer with [reader] in the server-stream slot.
 *
 * Every other slot is the same instance. The handler list is not rebuilt.
 */
private fun RuntimeComponents.replacingReader(reader: ServerStreamReader): RuntimeComponents {
    // The call layer keeps its other overrides. Only the reader changes.
    return RuntimeComponents(
        modelIntegrationResolver = modelIntegrationResolver,
        taskProtocolAdapter = taskProtocolAdapter,
        serviceAccessResolver = serviceAccessResolver,
        payloadEncoder = payloadEncoder,
        successPayloadDecoder = successPayloadDecoder,
        errorPayloadDecoder = errorPayloadDecoder,
        transport = transport,
        serverStreamReader = reader,
        authorizationHandlerResolver = authorizationHandlerResolver,
        authorizationHandlers = authorizationHandlers,
    )
}

/**
 * Reader that forwards each text piece and then delegates.
 *
 * The descriptor is the delegate's descriptor. The payload and its type id
 * come from the delegate unchanged.
 */
private class TextForwardingReader(
    private val delegate: ServerStreamReader,
    private val emitText: (String) -> Unit,
) : ServerStreamReader {
    /**
     * Identity of the reader selected for this call.
     */
    override val descriptor: ComponentDescriptor
        get() {
            // The wrapper is not a second reader. Callers still see the selected component.
            return delegate.descriptor
        }

    /**
     * Reads [frames] through the delegate and copies each text piece.
     *
     * The stream receives the piece, then the original callback receives it.
     * The returned payload is the delegate's payload.
     */
    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue {
        // The stream buffer receives the piece. The runtime callback still receives it.
        return delegate.read(frames, maxBodyBytes, maxFrameBytes) { text ->
            emitText(text)
            onText(text)
        }
    }
}

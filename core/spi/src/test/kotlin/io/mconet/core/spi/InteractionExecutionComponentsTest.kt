// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import kotlinx.coroutines.flow.Flow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks the frozen slots and the reader rule for each mode.
 */
class InteractionExecutionComponentsTest {
    /**
     * Keeps a unary snapshot without a reader and detaches the handler list.
     */
    @Test
    fun freezesAUnarySnapshotWithoutAReader() {
        val handler = SnapshotHandler()
        val handlers = mutableListOf<AuthorizationHandler>(handler)
        val plan = snapshotPlan()
        val components =
            InteractionExecutionComponents(
                mode = InteractionMode.unary,
                taskProtocolAdapter = SnapshotAdapter,
                serviceAccessResolver = SnapshotAccessResolver,
                payloadEncoder = SnapshotEncoder,
                successPayloadDecoder = SnapshotDecoder,
                errorPayloadDecoder = SnapshotDecoder,
                transport = SnapshotTransport,
                serverStreamReader = null,
                authorizationHandlerResolver = SnapshotAuthorizationResolver,
                authorizationHandlers = handlers,
                executionPlan = plan,
            )
        handlers.clear()

        // Unary has no reader. The handler list and plan stay as they were at construction.
        assertEquals(InteractionMode.unary, components.mode)
        assertNull(components.serverStreamReader)
        assertEquals(listOf(handler), components.authorizationHandlers)
        assertSame(plan, components.executionPlan)
        assertFailsWith<UnsupportedOperationException> {
            addHandler(components.authorizationHandlers, handler)
        }
    }

    /**
     * Keeps the reader when the mode is a server stream.
     */
    @Test
    fun keepsTheReaderForAServerStream() {
        val components =
            InteractionExecutionComponents(
                mode = InteractionMode.serverStream,
                taskProtocolAdapter = SnapshotAdapter,
                serviceAccessResolver = SnapshotAccessResolver,
                payloadEncoder = SnapshotEncoder,
                successPayloadDecoder = SnapshotDecoder,
                errorPayloadDecoder = SnapshotDecoder,
                transport = SnapshotTransport,
                serverStreamReader = SnapshotReader,
                authorizationHandlerResolver = SnapshotAuthorizationResolver,
                authorizationHandlers = emptyList(),
                executionPlan = snapshotPlan(),
            )

        // The reader is part of the server-stream snapshot. An empty handler list is allowed.
        assertSame(SnapshotReader, components.serverStreamReader)
        assertEquals(emptyList(), components.authorizationHandlers)
    }

    /**
     * Rejects a reader on a mode that is not a server stream.
     */
    @Test
    fun rejectsAReaderOutsideAServerStream() {
        val failure =
            assertFailsWith<IllegalArgumentException> {
                InteractionExecutionComponents(
                    mode = InteractionMode.of("extension.mode"),
                    taskProtocolAdapter = SnapshotAdapter,
                    serviceAccessResolver = SnapshotAccessResolver,
                    payloadEncoder = SnapshotEncoder,
                    successPayloadDecoder = SnapshotDecoder,
                    errorPayloadDecoder = SnapshotDecoder,
                    transport = SnapshotTransport,
                    serverStreamReader = SnapshotReader,
                    authorizationHandlerResolver = SnapshotAuthorizationResolver,
                    authorizationHandlers = emptyList(),
                    executionPlan = snapshotPlan(),
                )
            }

        // The mode text is not copied into the failure.
        assertEquals("A reader is present only for a server stream.", failure.message)
    }

    /**
     * Rejects a server stream that has no reader.
     */
    @Test
    fun rejectsAServerStreamWithoutAReader() {
        val failure =
            assertFailsWith<IllegalArgumentException> {
                InteractionExecutionComponents(
                    mode = InteractionMode.serverStream,
                    taskProtocolAdapter = SnapshotAdapter,
                    serviceAccessResolver = SnapshotAccessResolver,
                    payloadEncoder = SnapshotEncoder,
                    successPayloadDecoder = SnapshotDecoder,
                    errorPayloadDecoder = SnapshotDecoder,
                    transport = SnapshotTransport,
                    serverStreamReader = null,
                    authorizationHandlerResolver = SnapshotAuthorizationResolver,
                    authorizationHandlers = emptyList(),
                    executionPlan = snapshotPlan(),
                )
            }

        // The missing reader is reported without a plan or a credential.
        assertEquals("A server stream requires a reader.", failure.message)
    }
}

/**
 * Returns one plan stored by the snapshot.
 */
private fun snapshotPlan(): ProtocolExecutionPlan {
    // The plan is the same instance the snapshot must keep.
    return ProtocolExecutionPlan(
        method = "POST",
        path = "/v1/chat",
        primaryMediaType = "application/json",
        structuredSuffix = null,
        requestTypeId = OpenIdentifier.of("protocol.request"),
        successTypeId = OpenIdentifier.of("protocol.response"),
        errorTypeId = OpenIdentifier.of("json.value"),
        capabilities = emptySet(),
        bodySigningMode = "none",
    )
}

/**
 * Returns a descriptor for a snapshot test double.
 */
private fun snapshotDescriptor(name: String): ComponentDescriptor {
    // The name distinguishes the double. The snapshot does not execute it.
    return ComponentDescriptor(
        name = name,
        version = "0.1.0",
        capabilities = emptySet(),
        source = ComponentDescriptor.APPLICATION,
    )
}

/**
 * Adapter held by the snapshot. The snapshot does not call it.
 */
private object SnapshotAdapter : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("protocol.fixed")

    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean = unused()

    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> = unused()

    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> = unused()

    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> = unused()

    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError = unused()
}

/**
 * Access resolver held by the snapshot.
 */
private object SnapshotAccessResolver : ServiceAccessResolver {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("service-access.fixed")

    override fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess> = unused()
}

/**
 * Encoder held by the snapshot.
 */
private object SnapshotEncoder : PayloadEncoder {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("encoder.fixed")

    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes = unused()
}

/**
 * Decoder held by both decoder slots.
 */
private object SnapshotDecoder : PayloadDecoder {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("decoder.fixed")

    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue = unused()
}

/**
 * Transport held by the snapshot.
 */
private object SnapshotTransport : Transport {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("transport.fixed")

    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse = unused()
}

/**
 * Reader held by a server-stream snapshot.
 */
private object SnapshotReader : ServerStreamReader {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("reader.fixed")

    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue = unused()
}

/**
 * Authorization resolver held by the snapshot.
 */
private object SnapshotAuthorizationResolver : AuthorizationHandlerResolver {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("authorization.resolver.fixed")

    override fun resolve(
        authorization: Authorization,
        handlers: List<AuthorizationHandler>,
    ): AuthorizationHandler = unused()
}

/**
 * Handler used as one snapshotted candidate.
 */
private class SnapshotHandler : AuthorizationHandler {
    override val descriptor: ComponentDescriptor = snapshotDescriptor("authorization.snapshot")

    override fun supports(authorization: Authorization): Boolean {
        // The handler is only a list element. It does not accept a description.
        return false
    }

    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // The snapshot test does not apply a description.
        return request
    }
}

/**
 * Adds [handler] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addHandler(
    handlers: List<AuthorizationHandler>,
    handler: AuthorizationHandler,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = handlers as java.util.List<AuthorizationHandler>
    platformList.add(handler)
}

/**
 * Fails because the snapshot test does not execute a component.
 */
private fun unused(): Nothing {
    // Construction of the snapshot must not call into the stored components.
    error("The snapshot test does not execute a component.")
}

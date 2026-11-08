// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.Authorization
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks omitted slots, an explicit empty handler list, and a snapshotted handler list.
 */
class RuntimeComponentsTest {
    /**
     * Leaves every slot unset, including the handler list.
     */
    @Test
    fun leavesOmittedSlotsUnset() {
        val components = RuntimeComponents()

        // Null is omission. An empty handler list is not used as the omitted value.
        assertNull(components.modelIntegrationResolver)
        assertNull(components.taskProtocolAdapter)
        assertNull(components.serviceAccessResolver)
        assertNull(components.payloadEncoder)
        assertNull(components.successPayloadDecoder)
        assertNull(components.errorPayloadDecoder)
        assertNull(components.transport)
        assertNull(components.serverStreamReader)
        assertNull(components.authorizationHandlerResolver)
        assertNull(components.authorizationHandlers)
    }

    /**
     * Stores an empty handler list as an explicit candidate set.
     */
    @Test
    fun storesAnEmptyHandlerList() {
        val components = RuntimeComponents(authorizationHandlers = emptyList())

        // The list is present and empty, so this layer has no candidates.
        assertEquals(emptyList(), components.authorizationHandlers)
    }

    /**
     * Keeps the supplied handlers after the caller's list changes.
     */
    @Test
    fun snapshotsTheHandlerList() {
        val handler = SlotHandler()
        val handlers = mutableListOf<AuthorizationHandler>(handler)
        val components = RuntimeComponents(authorizationHandlers = handlers)
        handlers.clear()

        // The stored list still contains the handler and rejects later additions.
        val stored = components.authorizationHandlers
        assertEquals(listOf(handler), stored)
        assertFailsWith<UnsupportedOperationException> {
            addHandler(requireNotNull(stored), handler)
        }
    }
}

/**
 * Handler used only as a list element.
 */
private class SlotHandler : AuthorizationHandler {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.slot",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    override fun supports(authorization: Authorization): Boolean {
        // The slot test does not ask this handler to accept a description.
        return false
    }

    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // The slot test does not apply a description.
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

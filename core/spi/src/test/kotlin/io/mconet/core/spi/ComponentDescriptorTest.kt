// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks component source, capability snapshot, and optional ports.
 */
class ComponentDescriptorTest {
    /**
     * Stores the three sources and leaves both ports absent.
     */
    @Test
    fun storesTheAllowedSourcesWithoutPorts() {
        val sources = listOf(ComponentDescriptor.BUILTIN, ComponentDescriptor.PLUGIN, ComponentDescriptor.APPLICATION)

        // Each allowed source is stored unchanged, and omitted ports stay null.
        sources.forEach { source ->
            val descriptor =
                ComponentDescriptor(
                    name = " json.encoder ",
                    version = "0.1.0",
                    capabilities = emptySet(),
                    source = source,
                )
            assertEquals(" json.encoder ", descriptor.name)
            assertEquals(source, descriptor.source)
            assertNull(descriptor.requestTypeId)
            assertNull(descriptor.responseTypeId)
        }
    }

    /**
     * Snapshots capabilities and stores both ports.
     */
    @Test
    fun snapshotsCapabilitiesAndPorts() {
        val capabilities = mutableSetOf(OpenIdentifier.of("capability.encode"))
        val descriptor =
            ComponentDescriptor(
                name = "json.encoder",
                version = "0.1.0",
                capabilities = capabilities,
                source = ComponentDescriptor.BUILTIN,
                requestTypeId = OpenIdentifier.of("json.value"),
                responseTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
            )
        capabilities.add(OpenIdentifier.of("capability.extra"))

        // The extra capability added after construction is not part of the descriptor.
        assertEquals(setOf(OpenIdentifier.of("capability.encode")), descriptor.capabilities)
        assertEquals("json.value", descriptor.requestTypeId?.value)
        assertEquals("protocol.openai.chat-response", descriptor.responseTypeId?.value)
        assertFailsWith<UnsupportedOperationException> {
            addCapability(descriptor.capabilities, OpenIdentifier.of("capability.other"))
        }
    }

    /**
     * Rejects a source outside the three recorded origins.
     */
    @Test
    fun rejectsAnUnknownSource() {
        assertFailsWith<IllegalArgumentException> {
            ComponentDescriptor(
                name = "json.encoder",
                version = "0.1.0",
                capabilities = emptySet(),
                source = "remote",
            )
        }
    }
}

/**
 * Adds [capability] through the Java set implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addCapability(
    capabilities: Set<OpenIdentifier>,
    capability: OpenIdentifier,
) {
    // The snapshot is a java.util.Set. Its add method is unsupported.
    val platformSet = capabilities as java.util.Set<OpenIdentifier>
    platformSet.add(capability)
}

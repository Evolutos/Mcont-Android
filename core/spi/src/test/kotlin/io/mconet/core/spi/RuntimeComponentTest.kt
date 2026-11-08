// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a runtime component exposes its descriptor.
 */
class RuntimeComponentTest {
    /**
     * Returns the descriptor supplied by the component.
     */
    @Test
    fun exposesTheDescriptor() {
        val descriptor =
            ComponentDescriptor(
                name = "json.encoder",
                version = "0.1.0",
                capabilities = setOf(OpenIdentifier.of("capability.encode")),
                source = ComponentDescriptor.BUILTIN,
            )
        val component = DescriptorComponent(descriptor)

        // The component has no behavior besides the descriptor it was given.
        assertEquals(descriptor, component.descriptor)
    }
}

/**
 * Component that stores only a descriptor.
 */
private class DescriptorComponent(
    override val descriptor: ComponentDescriptor,
) : RuntimeComponent

// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks that an execution plan keeps its ports and media-type fields apart.
 */
class ProtocolExecutionPlanTest {
    /**
     * Stores the method, path, exact media type, and signing mode without a suffix.
     */
    @Test
    fun storesAnExactMediaTypeWithoutASuffix() {
        val plan =
            ProtocolExecutionPlan(
                method = " POST ",
                path = " /v1/chat ",
                primaryMediaType = " application/json ",
                structuredSuffix = null,
                requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
                successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
                errorTypeId = OpenIdentifier.of("json.value"),
                capabilities = emptySet(),
                bodySigningMode = " none ",
            )

        // Nothing is trimmed, and a missing suffix stays missing.
        assertEquals(" POST ", plan.method)
        assertEquals(" /v1/chat ", plan.path)
        assertEquals(" application/json ", plan.primaryMediaType)
        assertNull(plan.structuredSuffix)
        assertEquals(" none ", plan.bodySigningMode)
        assertEquals("protocol.openai.chat-request", plan.requestTypeId.value)
        assertEquals("protocol.openai.chat-response", plan.successTypeId.value)
        assertEquals("json.value", plan.errorTypeId.value)
    }

    /**
     * Snapshots capabilities and keeps a suffix without adding a plus sign.
     */
    @Test
    fun snapshotsCapabilitiesAndTheSuffix() {
        val capabilities = mutableSetOf(OpenIdentifier.of("capability.tools"))
        val plan =
            ProtocolExecutionPlan(
                method = "POST",
                path = "/v1/chat",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
                requestTypeId = OpenIdentifier.of("protocol.openai.chat-request"),
                successTypeId = OpenIdentifier.of("protocol.openai.chat-response"),
                errorTypeId = OpenIdentifier.of("json.value"),
                capabilities = capabilities,
                bodySigningMode = "none",
            )
        capabilities.add(OpenIdentifier.of("capability.extra"))

        // The suffix is the stored word. A later capability is not part of the plan.
        assertEquals("json", plan.structuredSuffix)
        assertEquals(setOf(OpenIdentifier.of("capability.tools")), plan.capabilities)
        assertFailsWith<UnsupportedOperationException> {
            addCapability(plan.capabilities, OpenIdentifier.of("capability.other"))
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

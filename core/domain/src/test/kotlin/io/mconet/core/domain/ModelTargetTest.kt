// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that a [ModelTarget] keeps service, protocol, and model name apart.
 */
class ModelTargetTest {
    /**
     * Stores each identity exactly as supplied.
     */
    @Test
    fun keepsServiceProtocolAndModelNameSeparate() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "service.chat/gpt-4",
                deploymentId = " deployment ",
            )

        // A slash inside the model name does not change the service or protocol.
        assertEquals("service.chat", target.serviceId.value)
        assertEquals("openai.chat.completions", target.protocolId.value)
        assertEquals("service.chat/gpt-4", target.modelName)
        assertEquals(" deployment ", target.deploymentId)
    }

    /**
     * Leaves the deployment absent when the caller does not supply one.
     */
    @Test
    fun leavesDeploymentAbsent() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-4",
            )

        // Absence is null rather than an empty deployment name.
        assertNull(target.deploymentId)
        assertEquals("gpt-4", target.modelName)
    }
}

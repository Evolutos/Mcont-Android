// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Checks that a model request keeps its target, task, and optional access.
 */
class ModelRequestTest {
    /**
     * Requires a target and task, and leaves access absent unless supplied.
     */
    @Test
    fun requiresTargetAndTask() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "service.chat/gpt-4",
            )
        val task = ConversationTask(TaskDescriptor(OpenIdentifier.of("conversation.generate")))
        val request = ModelRequest(target, task)

        // The model name stays on the target. Access is null rather than an empty layer.
        assertEquals("service.chat/gpt-4", request.target.modelName)
        assertEquals(task, request.task)
        assertNull(request.serviceAccess)
    }

    /**
     * Stores an access layer supplied on the request.
     */
    @Test
    fun storesSuppliedServiceAccess() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-4",
            )
        val task = ConversationTask(TaskDescriptor(OpenIdentifier.of("conversation.generate")))
        val access = ServiceAccess(endpoint = UriValue.absolute("https://api.example/v1"))
        val request = ModelRequest(target, task, access)

        // The request keeps the supplied endpoint and does not merge another layer.
        assertEquals(access, request.serviceAccess)
    }
}

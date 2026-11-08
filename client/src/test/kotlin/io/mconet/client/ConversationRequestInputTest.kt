// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.authorization.standard.NoAuthorization
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Checks that a convenience request keeps its target and optional facts.
 */
class ConversationRequestInputTest {
    /**
     * Requires a target and leaves tools and access absent.
     */
    @Test
    fun storesTheTargetAndDetachesMessages() {
        val message = ConversationMessage(role = "user", text = "hello")
        val messages = mutableListOf(message)
        val input = ConversationRequestInput(target(), messages)
        messages.clear()

        // The message order is kept after the caller list changes. Nothing else is filled in.
        assertEquals(target(), input.target)
        assertEquals(listOf(message), input.messages)
        assertNull(input.tools)
        assertNull(input.serviceAccess)
    }

    /**
     * Keeps an empty tool list distinct from an omitted list.
     */
    @Test
    fun keepsAnEmptyToolListAndTheServiceAccess() {
        val access = ServiceAccess(UriValue.parse("https://api.example/v1"), NoAuthorization)
        val tools = mutableListOf<ConversationTool>()
        val input =
            ConversationRequestInput(
                target = target(),
                messages = emptyList(),
                tools = tools,
                serviceAccess = access,
            )
        tools +=
            ConversationTool(
                OpenIdentifier.of("tool.lookup"),
                JsonValue.ObjectValue.of(emptyList()),
            )

        // An empty declaration list stays empty. The access object is the one supplied.
        assertTrue(input.messages.isEmpty())
        assertEquals(emptyList(), input.tools)
        assertEquals(access, input.serviceAccess)
    }

    /**
     * Returns the target used by these tests.
     */
    private fun target(): ModelTarget {
        // The protocol is stored, not derived from the model name.
        return ModelTarget(
            serviceId = OpenIdentifier.of("service.vendor"),
            protocolId = OpenIdentifier.of("openai.chat.completions"),
            modelName = "m",
        )
    }
}
